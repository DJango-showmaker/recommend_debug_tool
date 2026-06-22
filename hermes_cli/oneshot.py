"""Oneshot (-z) mode: send a prompt, get the final content block, exit.

Bypasses cli.py entirely.  No banner, no spinner, no session_id line,
no stderr chatter.  Just the agent's final text to stdout.

Toolsets = explicit --toolsets when provided, otherwise whatever the user has
configured for "cli" in `hermes tools`.
Rules / memory / AGENTS.md / preloaded skills = same as a normal chat turn.
Approvals = auto-bypassed (HERMES_YOLO_MODE=1 is set for the call).
Working directory = the user's CWD (AGENTS.md etc. resolve from there as usual).

Model / provider selection mirrors `hermes chat`:
    - Both optional. If omitted, use the user's configured default.
    - If both given, pair them exactly as given.
    - If only --model given, auto-detect the provider that serves it.
    - If only --provider given, error out (ambiguous — caller must pick a model).

Env var fallbacks (used when the corresponding arg is not passed):
    - HERMES_INFERENCE_MODEL
"""

from __future__ import annotations

import logging
import os
import sys
import time
import uuid
import json
from contextlib import redirect_stderr, redirect_stdout
from dataclasses import dataclass
from typing import Any, Callable, Optional

from hermes_cli.fallback_config import get_fallback_chain

logger = logging.getLogger(__name__)


def _chat_diag(message: str, *args: object, exc_info: bool = False) -> None:
    """Emit API chat diagnostics through logging and stderr.

    Remote container entrypoints often only capture stdout/stderr, while the
    Hermes logging handlers write to ``$HERMES_HOME/logs``. Emit to both so a
    stuck HTTP turn can be diagnosed from the platform log alone.
    """
    text = message % args if args else message
    logger.info(text, exc_info=exc_info)
    try:
        sys.stderr.write(f"[api-chat] {time.strftime('%Y-%m-%d %H:%M:%S')} {text}\n")
        sys.stderr.flush()
    except Exception:
        pass


@dataclass
class ChatTurnResult:
    session_id: str
    response: str
    message_count: int
    loaded_skills: list[str]
    missing_skills: list[str]


ChatStreamCallback = Callable[[str, dict[str, Any]], None]


class ChatTurnError(ValueError):
    def __init__(self, message: str, status_code: int = 400):
        super().__init__(message)
        self.message = message
        self.status_code = status_code


def _normalize_toolsets(toolsets: object = None) -> list[str] | None:
    if toolsets is None:
        return None

    raw_items = [toolsets] if isinstance(toolsets, str) else toolsets
    if not isinstance(raw_items, (list, tuple)):
        raw_items = [raw_items]

    normalized: list[str] = []
    for item in raw_items:
        if isinstance(item, str):
            normalized.extend(part.strip() for part in item.split(","))
        else:
            normalized.append(str(item).strip())

    return [item for item in normalized if item]


def _normalize_skills(skills: object = None) -> list[str] | None:
    if skills is None:
        return None

    raw_items = [skills] if isinstance(skills, str) else skills
    if not isinstance(raw_items, (list, tuple)):
        raw_items = [raw_items]

    normalized: list[str] = []
    for item in raw_items:
        if isinstance(item, str):
            normalized.extend(part.strip() for part in item.split(","))
        else:
            normalized.append(str(item).strip())

    seen: set[str] = set()
    deduped: list[str] = []
    for item in normalized:
        if item and item not in seen:
            seen.add(item)
            deduped.append(item)
    return deduped


def _read_api_chat_skills(session_db, session_id: str) -> list[str]:
    try:
        row = session_db.get_session(session_id)
    except Exception:
        row = None
    if not row:
        return []

    raw = row.get("model_config")
    if not raw:
        return []
    try:
        data = json.loads(raw) if isinstance(raw, str) else raw
    except Exception:
        return []
    if not isinstance(data, dict):
        return []
    skills = data.get("api_chat_skills")
    if not isinstance(skills, list):
        return []
    return _normalize_skills(skills) or []


def _write_api_chat_skills(session_db, session_id: str, skills: list[str]) -> None:
    normalized = _normalize_skills(skills) or []
    try:
        row = session_db.get_session(session_id)
    except Exception:
        row = None
    if row is None:
        try:
            session_db.create_session(session_id=session_id, source="api")
        except Exception:
            pass
        row = {}

    data = {}
    raw = row.get("model_config") if isinstance(row, dict) else None
    if raw:
        try:
            parsed = json.loads(raw) if isinstance(raw, str) else raw
            if isinstance(parsed, dict):
                data.update(parsed)
        except Exception:
            data = {}
    data["api_chat_skills"] = normalized
    session_db.update_session_meta(session_id, json.dumps(data, ensure_ascii=False))


def _validate_explicit_toolsets(toolsets: object = None) -> tuple[list[str] | None, str | None]:
    normalized = _normalize_toolsets(toolsets)
    if normalized is None:
        return None, None
    if not normalized:
        return [], None

    try:
        from toolsets import validate_toolset
    except Exception as exc:
        return None, f"hermes -z: failed to validate --toolsets: {exc}\n"

    built_in = [name for name in normalized if validate_toolset(name)]
    unresolved = [name for name in normalized if name not in built_in]

    if unresolved:
        try:
            from hermes_cli.plugins import discover_plugins

            discover_plugins()
            plugin_valid = [name for name in unresolved if validate_toolset(name)]
        except Exception:
            plugin_valid = []

        if plugin_valid:
            built_in.extend(plugin_valid)
            unresolved = [name for name in unresolved if name not in plugin_valid]

    if any(name in {"all", "*"} for name in built_in):
        ignored = [name for name in normalized if name not in {"all", "*"}]
        if ignored:
            sys.stderr.write(
                "hermes -z: --toolsets all enables every toolset; "
                f"ignoring additional entries: {', '.join(ignored)}\n"
            )
        return None, None

    mcp_names: set[str] = set()
    mcp_disabled: set[str] = set()
    if unresolved:
        try:
            from hermes_cli.config import read_raw_config
            from hermes_cli.tools_config import _parse_enabled_flag

            cfg = read_raw_config()
            mcp_servers = cfg.get("mcp_servers") if isinstance(cfg.get("mcp_servers"), dict) else {}
            for name, server_cfg in mcp_servers.items():
                if not isinstance(server_cfg, dict):
                    continue
                if _parse_enabled_flag(server_cfg.get("enabled", True), default=True):
                    mcp_names.add(str(name))
                else:
                    mcp_disabled.add(str(name))
        except Exception:
            mcp_names = set()
            mcp_disabled = set()

    mcp_valid = [name for name in unresolved if name in mcp_names]
    disabled = [name for name in unresolved if name in mcp_disabled]
    unknown = [name for name in unresolved if name not in mcp_names and name not in mcp_disabled]
    valid = built_in + mcp_valid

    if unknown:
        sys.stderr.write(f"hermes -z: ignoring unknown --toolsets entries: {', '.join(unknown)}\n")
    if disabled:
        sys.stderr.write(
            "hermes -z: ignoring disabled MCP servers (set enabled: true in config.yaml to use): "
            f"{', '.join(disabled)}\n"
        )

    if not valid:
        return None, "hermes -z: --toolsets did not contain any valid toolsets.\n"

    return valid, None


def run_oneshot(
    prompt: str,
    model: Optional[str] = None,
    provider: Optional[str] = None,
    toolsets: object = None,
) -> int:
    """Execute a single prompt and print only the final content block.

    Args:
        prompt: The user message to send.
        model: Optional model override. Falls back to HERMES_INFERENCE_MODEL
            env var, then config.yaml's model.default / model.model.
        provider: Optional provider override. Falls back to config.yaml's
            model.provider, then "auto".
        toolsets: Optional comma-separated string or iterable of toolsets.

    Returns the exit code.  Caller should sys.exit() with the return.
    """
    # Silence every stdlib logger for the duration.  AIAgent, tools, and
    # provider adapters all log to stderr through the root logger; file
    # handlers added by setup_logging() keep working (they're attached to
    # the root logger's handler list, not affected by level), but no
    # bytes reach the terminal.
    logging.disable(logging.CRITICAL)

    # --provider without --model is ambiguous: carrying the user's configured
    # model across to a different provider is usually wrong (that provider may
    # not host it), and silently picking the provider's catalog default hides
    # the mismatch.  Require the caller to be explicit.  Validate BEFORE the
    # stderr redirect so the message actually reaches the terminal.
    env_model_early = os.getenv("HERMES_INFERENCE_MODEL", "").strip()
    if provider and not ((model or "").strip() or env_model_early):
        sys.stderr.write(
            "hermes -z: --provider requires --model (or HERMES_INFERENCE_MODEL). "
            "Pass both explicitly, or neither to use your configured defaults.\n"
        )
        return 2

    explicit_toolsets, toolsets_error = _validate_explicit_toolsets(toolsets)
    if toolsets_error:
        sys.stderr.write(toolsets_error)
        return 2
    use_config_toolsets = _normalize_toolsets(toolsets) is None

    # Auto-approve any shell / tool approvals.  Non-interactive by
    # definition — a prompt would hang forever.
    os.environ["HERMES_YOLO_MODE"] = "1"
    os.environ["HERMES_ACCEPT_HOOKS"] = "1"

    # Redirect stderr AND stdout to devnull for the entire call tree.
    # We'll print the final response to the real stdout at the end.
    real_stdout = sys.stdout
    real_stderr = sys.stderr
    devnull = open(os.devnull, "w", encoding="utf-8")

    response: Optional[str] = None
    failure: BaseException | None = None
    try:
        with redirect_stdout(devnull), redirect_stderr(devnull):
            try:
                response = _run_agent(
                    prompt,
                    model=model,
                    provider=provider,
                    toolsets=explicit_toolsets,
                    use_config_toolsets=use_config_toolsets,
                )
            except BaseException as exc:  # noqa: BLE001
                # Capture anything that escapes the agent (including OSError
                # from prompt_toolkit/Vt100 when stdout is a non-TTY pipe,
                # KeyboardInterrupt, SystemExit, etc.) so we can surface it on
                # the real stderr instead of crashing past the redirect with a
                # traceback that the caller never sees. A silent exit in a
                # cron / SSH / subprocess context is the worst failure mode.
                # See #30623.
                failure = exc
    finally:
        try:
            devnull.close()
        except Exception:
            pass

    if failure is not None:
        # Re-raise control-flow exceptions so the parent handles them as usual
        # (Ctrl-C / explicit sys.exit() inside the agent).
        if isinstance(failure, (KeyboardInterrupt, SystemExit)):
            raise failure
        real_stderr.write(f"hermes -z: agent failed: {failure}\n")
        real_stderr.flush()
        return 1

    if not (response or "").strip():
        real_stderr.write("hermes -z: no final response was produced; treating the run as failed.\n")
        real_stderr.flush()
        return 1

    assert response is not None  # narrowed by the empty-response guard above
    real_stdout.write(response)
    if not response.endswith("\n"):
        real_stdout.write("\n")
    real_stdout.flush()
    return 0


def _create_session_db_for_oneshot():
    """Best-effort SessionDB for ``hermes -z`` / oneshot mode.

    Oneshot bypasses ``HermesCLI._init_agent()``, so it must wire the SQLite
    session store itself. Without this, the ``session_search``/recall tool is
    advertised but every call returns "Session database not available.".
    """
    try:
        from hermes_state import SessionDB

        return SessionDB()
    except Exception as exc:
        logging.debug("SQLite session store not available for oneshot mode: %s", exc)
        return None


def _run_agent(
    prompt: str,
    model: Optional[str] = None,
    provider: Optional[str] = None,
    toolsets: object = None,
    use_config_toolsets: bool = True,
) -> str:
    """Build an AIAgent exactly like a normal CLI chat turn would, then
    run a single conversation.  Returns the final response string."""
    session_db = _create_session_db_for_oneshot()
    agent = _build_agent(
        model=model,
        provider=provider,
        toolsets=toolsets,
        use_config_toolsets=use_config_toolsets,
        session_db=session_db,
        platform="cli",
    )

    return agent.chat(prompt) or ""


def _build_agent(
    *,
    model: Optional[str] = None,
    provider: Optional[str] = None,
    toolsets: object = None,
    use_config_toolsets: bool = True,
    session_db=None,
    session_id: Optional[str] = None,
    platform: str = "cli",
    extra_toolsets: object = None,
    ephemeral_system_prompt: Optional[str] = None,
    stream_delta_callback: Optional[Callable[[str], None]] = None,
    reasoning_callback: Optional[Callable[[str], None]] = None,
    thinking_callback: Optional[Callable[[str], None]] = None,
    tool_progress_callback: Optional[Callable[..., None]] = None,
    tool_complete_callback: Optional[Callable[..., None]] = None,
    tool_gen_callback: Optional[Callable[[str], None]] = None,
    clarify_callback: Optional[Callable[[str, Optional[list[str]]], str]] = None,
):
    """Build an AIAgent with the same runtime/model/toolset resolution as
    oneshot mode. ``platform`` controls the persisted session source; default
    toolsets still come from the CLI platform for backwards compatibility."""
    # Imports are local so they don't run when hermes is invoked for
    # other commands (keeps top-level CLI startup cheap).
    _chat_diag(
        "api chat build agent start: session=%s platform=%s model_override=%s provider_override=%s use_config_toolsets=%s explicit_toolsets=%s",
        session_id or "",
        platform,
        bool((model or "").strip()),
        bool((provider or "").strip()),
        use_config_toolsets,
        _normalize_toolsets(toolsets),
    )
    _chat_diag("api chat build agent importing dependencies: session=%s", session_id or "")
    from hermes_cli.config import load_config
    from hermes_cli.models import detect_provider_for_model
    from hermes_cli.runtime_provider import resolve_runtime_provider
    from hermes_cli.tools_config import _get_platform_tools
    from run_agent import AIAgent

    _chat_diag("api chat build agent loading config: session=%s", session_id or "")
    cfg = load_config()
    _chat_diag("api chat build agent loaded config: session=%s", session_id or "")

    # Resolve effective model: explicit arg → env var → config.
    model_cfg = cfg.get("model") or {}
    if isinstance(model_cfg, str):
        cfg_model = model_cfg
    else:
        cfg_model = model_cfg.get("default") or model_cfg.get("model") or ""

    env_model = os.getenv("HERMES_INFERENCE_MODEL", "").strip()
    effective_model = (model or "").strip() or env_model or cfg_model
    _chat_diag(
        "api chat build agent resolved model: session=%s model=%s env_model=%s",
        session_id or "",
        effective_model or "",
        bool(env_model),
    )

    # Resolve effective provider: explicit arg → (auto-detect from model if
    # model was explicit) → env / config (handled inside resolve_runtime_provider).
    #
    # When --model is given without --provider, auto-detect the provider that
    # serves that model — same semantic as `/model <name>` in an interactive
    # session.  Without this, resolve_runtime_provider() would fall back to
    # the user's configured default provider, which may not host the model
    # the caller just asked for.
    effective_provider = (provider or "").strip() or None
    explicit_base_url_from_alias: Optional[str] = None
    if effective_provider is None and (model or env_model):
        # Only auto-detect when the model was explicitly requested via arg or
        # env var (not when it came from config — that's the "use my defaults"
        # path and the configured provider is already correct).
        explicit_model = (model or "").strip() or env_model
        if explicit_model:
            # First check DIRECT_ALIASES populated from config.yaml `model_aliases:`.
            # These map a user-defined alias to (model, provider, base_url) for
            # endpoints not in any catalog (local servers, custom proxies, etc.).
            try:
                from hermes_cli import model_switch as _ms
                _ms._ensure_direct_aliases()
                direct = _ms.DIRECT_ALIASES.get(explicit_model.strip().lower())
            except Exception:
                direct = None
            if direct is not None:
                effective_model = direct.model
                effective_provider = direct.provider
                if direct.base_url:
                    explicit_base_url_from_alias = direct.base_url.rstrip("/")
            else:
                cfg_provider = ""
                if isinstance(model_cfg, dict):
                    cfg_provider = str(model_cfg.get("provider") or "").strip().lower()
                current_provider = (
                    cfg_provider
                    or os.getenv("HERMES_INFERENCE_PROVIDER", "").strip().lower()
                    or "auto"
                )
                _chat_diag(
                    "api chat build agent detecting provider: session=%s model=%s current_provider=%s",
                    session_id or "",
                    explicit_model,
                    current_provider,
                )
                detected = detect_provider_for_model(explicit_model, current_provider)
                if detected:
                    effective_provider, effective_model = detected

    _chat_diag(
        "api chat build agent resolving runtime: session=%s provider=%s model=%s alias_base_url=%s",
        session_id or "",
        effective_provider or "",
        effective_model or "",
        bool(explicit_base_url_from_alias),
    )
    runtime = resolve_runtime_provider(
        requested=effective_provider,
        target_model=effective_model or None,
        explicit_base_url=explicit_base_url_from_alias,
    )
    _chat_diag(
        "api chat build agent resolved runtime: session=%s provider=%s api_mode=%s base_url_set=%s api_key_set=%s credential_pool=%s",
        session_id or "",
        runtime.get("provider") or "",
        runtime.get("api_mode") or "",
        bool(runtime.get("base_url")),
        bool(runtime.get("api_key")),
        bool(runtime.get("credential_pool")),
    )

    # Pull in explicit toolsets when provided; otherwise use whatever the user
    # has enabled for "cli". sorted() gives stable ordering for config-derived
    # sets; explicit values preserve user order.
    toolsets_list = _normalize_toolsets(toolsets)
    if toolsets_list is None and use_config_toolsets:
        _chat_diag(
            "api chat build agent loading configured toolsets: session=%s",
            session_id or "",
        )
        toolsets_list = sorted(_get_platform_tools(cfg, "cli"))
    extra_toolsets_list = _normalize_toolsets(extra_toolsets) or []
    if extra_toolsets_list:
        merged_toolsets = list(toolsets_list or [])
        for name in extra_toolsets_list:
            if name not in merged_toolsets:
                merged_toolsets.append(name)
        toolsets_list = merged_toolsets
    _chat_diag(
        "api chat build agent resolved toolsets: session=%s toolsets=%s",
        session_id or "",
        toolsets_list,
    )

    # Read the effective fallback chain from profile config so oneshot workers
    # honour the same merge semantics as interactive CLI and gateway sessions.
    _chat_diag("api chat build agent loading fallback chain: session=%s", session_id or "")
    _fb = get_fallback_chain(cfg)
    _chat_diag(
        "api chat build agent loaded fallback chain: session=%s fallback_count=%d",
        session_id or "",
        len(_fb or []),
    )

    _chat_diag(
        "api chat build agent constructing AIAgent: session=%s provider=%s model=%s toolset_count=%d",
        session_id or "",
        runtime.get("provider") or "",
        effective_model or "",
        len(toolsets_list or []),
    )
    agent = AIAgent(
        api_key=runtime.get("api_key"),
        base_url=runtime.get("base_url"),
        provider=runtime.get("provider"),
        api_mode=runtime.get("api_mode"),
        model=effective_model,
        enabled_toolsets=toolsets_list,
        quiet_mode=True,
        platform=platform,
        session_id=session_id,
        session_db=session_db,
        credential_pool=runtime.get("credential_pool"),
        fallback_model=_fb or None,
        ephemeral_system_prompt=ephemeral_system_prompt,
        stream_delta_callback=stream_delta_callback,
        reasoning_callback=reasoning_callback,
        thinking_callback=thinking_callback,
        tool_progress_callback=tool_progress_callback,
        tool_complete_callback=tool_complete_callback,
        tool_gen_callback=tool_gen_callback,
        # Interactive callbacks are intentionally NOT wired beyond this
        # one.  In oneshot mode there's no user sitting at a terminal:
        #   - clarify  → returns a synthetic "pick a default" instruction
        #                so the agent continues instead of stalling on
        #                the tool's built-in "not available" error
        #   - sudo password prompt → terminal_tool gates on
        #                HERMES_INTERACTIVE which we never set
        #   - shell-hook approval → auto-approved via HERMES_ACCEPT_HOOKS=1
        #                (set above); also falls back to deny on non-tty
        #   - dangerous-command approval → bypassed via HERMES_YOLO_MODE=1
        #   - skill secret capture → returns gracefully when no callback set
        clarify_callback=clarify_callback or _oneshot_clarify_callback,
    )
    _chat_diag(
        "api chat build agent constructed AIAgent: session=%s agent_session=%s",
        session_id or "",
        getattr(agent, "session_id", None) or "",
    )

    # Belt-and-braces: make sure AIAgent doesn't invoke any streaming
    # display callbacks that would bypass our stdout capture. Streaming
    # HTTP callers pass explicit callbacks above and keep them wired.
    agent.suppress_status_output = True
    if stream_delta_callback is None:
        agent.stream_delta_callback = None
    if tool_gen_callback is None:
        agent.tool_gen_callback = None
    _chat_diag("api chat build agent ready: session=%s", session_id or "")

    return agent


def _tool_result_preview(value: object, limit: int = 1200) -> str:
    if value is None:
        return ""
    if isinstance(value, str):
        text = value
    else:
        try:
            text = json.dumps(value, ensure_ascii=False)
        except Exception:
            text = str(value)
    if len(text) > limit:
        return text[:limit] + "..."
    return text


def _save_data_url_to_disk(data_url: str, name: str) -> Optional[str]:
    """Persist a ``data:image/...;base64,...`` URL to ``~/.hermes/cache/vision/``.

    Returns the absolute file path on success, ``None`` on failure.
    """
    import base64 as _b64
    from pathlib import Path

    try:
        from hermes_cli.config import get_hermes_home
        cache_dir = Path(get_hermes_home()) / "cache" / "vision"
    except Exception:
        cache_dir = Path.home() / ".hermes" / "cache" / "vision"
    cache_dir.mkdir(parents=True, exist_ok=True)

    try:
        header, encoded = data_url.split(",", 1)
        raw = _b64.b64decode(encoded, validate=True)
    except Exception:
        return None

    ext = ".png"
    if "image/jpeg" in header or "image/jpg" in header:
        ext = ".jpg"
    elif "image/webp" in header:
        ext = ".webp"
    elif "image/gif" in header:
        ext = ".gif"

    stem = os.path.splitext(name)[0] if name else "image"
    ts = int(time.time() * 1000)
    filename = f"{stem}-{ts}{ext}"
    filepath = cache_dir / filename
    try:
        filepath.write_bytes(raw)
        return str(filepath)
    except Exception:
        return None


def _message_with_image_attachments(message: str, attachments: object = None) -> object:
    """Build OpenAI-style multimodal content from dashboard image attachments.

    For ``data:image/...`` attachments the base64 payload is also written to
    ``~/.hermes/cache/vision/`` so that downstream skill tools (PIL scene
    matching, EXIF extraction, OCR, etc.) can ``open()`` the file by path.
    The text hint becomes ``[Image attached at: /absolute/path]`` — the same
    format CLI/desktop uses — so skills like ``search-rec-screenshot`` work
    identically whether the image came from a local drag-drop or a web paste.
    """
    if not isinstance(attachments, list) or not attachments:
        return message

    image_parts: list[dict[str, Any]] = []
    hint_lines: list[str] = []
    for index, raw in enumerate(attachments, start=1):
        if not isinstance(raw, dict):
            continue
        kind = str(raw.get("type") or "").lower()
        mime = str(raw.get("mime_type") or raw.get("mimeType") or "").lower()
        if kind not in ("", "image") and not mime.startswith("image/"):
            continue
        url = str(raw.get("data_url") or raw.get("dataUrl") or raw.get("url") or "").strip()
        if not (url.startswith("data:image/") or url.startswith("http://") or url.startswith("https://")):
            continue
        name = str(raw.get("name") or f"image-{index}").strip()
        image_parts.append({"type": "image_url", "image_url": {"url": url}})
        if url.startswith("data:image/"):
            saved_path = _save_data_url_to_disk(url, name)
            if saved_path:
                hint_lines.append(f"[Image attached at: {saved_path}]")
            else:
                hint_lines.append(f"[Image attached: {name}]")
        else:
            hint_lines.append(f"[Image attached: {name}]")

    if not image_parts:
        return message

    text = (message or "").strip() or "请分析这张图片"
    if hint_lines:
        text = text + "\n\n" + "\n".join(hint_lines)
    return [{"type": "text", "text": text}, *image_parts]


def run_chat_turn_text(
    message: str,
    session_id: Optional[str] = None,
    model: Optional[str] = None,
    provider: Optional[str] = None,
    toolsets: object = None,
    skills: object = None,
) -> ChatTurnResult:
    """Run one DB-backed non-interactive chat turn for the dashboard HTTP API."""
    started = time.monotonic()
    requested_session_id = (session_id or "").strip()
    requested_skills = _normalize_skills(skills)
    _chat_diag(
        "api chat turn start: requested_session=%s message_chars=%d model_override=%s provider_override=%s toolsets_explicit=%s skills_explicit=%s",
        requested_session_id or "<new>",
        len(message) if isinstance(message, str) else -1,
        bool((model or "").strip()),
        bool((provider or "").strip()),
        _normalize_toolsets(toolsets) is not None,
        requested_skills is not None,
    )

    if not isinstance(message, str) or not message.strip():
        _chat_diag(
            "api chat turn rejected: requested_session=%s reason=empty_message",
            requested_session_id or "<new>",
        )
        raise ChatTurnError("message must not be empty", status_code=400)

    env_model_early = os.getenv("HERMES_INFERENCE_MODEL", "").strip()
    if provider and not ((model or "").strip() or env_model_early):
        _chat_diag(
            "api chat turn rejected: requested_session=%s reason=provider_without_model",
            requested_session_id or "<new>",
        )
        raise ChatTurnError(
            "--provider requires --model (or HERMES_INFERENCE_MODEL)",
            status_code=400,
        )

    _chat_diag(
        "api chat turn validating toolsets: requested_session=%s",
        requested_session_id or "<new>",
    )
    explicit_toolsets, toolsets_error = _validate_explicit_toolsets(toolsets)
    if toolsets_error:
        _chat_diag(
            "api chat turn rejected: requested_session=%s reason=invalid_toolsets",
            requested_session_id or "<new>",
        )
        raise ChatTurnError(toolsets_error.strip(), status_code=400)
    use_config_toolsets = _normalize_toolsets(toolsets) is None

    os.environ["HERMES_YOLO_MODE"] = "1"
    os.environ["HERMES_ACCEPT_HOOKS"] = "1"

    _chat_diag(
        "api chat turn opening session db: requested_session=%s",
        requested_session_id or "<new>",
    )
    session_db = _create_session_db_for_oneshot()
    if session_db is None:
        _chat_diag(
            "api chat turn failed: requested_session=%s reason=session_db_unavailable",
            requested_session_id or "<new>",
        )
        raise ChatTurnError("session database is not available", status_code=500)

    try:
        if requested_session_id:
            _chat_diag(
                "api chat turn resolving resume session: requested_session=%s",
                requested_session_id,
            )
            effective_session_id = session_db.resolve_resume_session_id(
                requested_session_id
            )
        else:
            effective_session_id = f"api_{uuid.uuid4().hex}"
            _chat_diag(
                "api chat turn created new session id: effective_session=%s",
                effective_session_id,
            )

        if requested_session_id and effective_session_id != requested_session_id:
            _chat_diag(
                "api chat turn resolved session redirect: requested_session=%s effective_session=%s",
                requested_session_id,
                effective_session_id,
            )

        _chat_diag(
            "api chat turn loading history: effective_session=%s",
            effective_session_id,
        )
        conversation_history = session_db.get_messages_as_conversation(
            effective_session_id,
            include_ancestors=True,
        )
        _chat_diag(
            "api chat turn loaded history: effective_session=%s history_messages=%d",
            effective_session_id,
            len(conversation_history),
        )

        existing_skills = _read_api_chat_skills(session_db, effective_session_id)
        requested_skill_list = requested_skills or []
        effective_skill_identifiers = list(existing_skills)
        for name in requested_skill_list:
            if name not in effective_skill_identifiers:
                effective_skill_identifiers.append(name)

        skill_prompt = ""
        loaded_skills: list[str] = []
        missing_skills: list[str] = []
        if effective_skill_identifiers:
            _chat_diag(
                "api chat turn loading skills: effective_session=%s requested=%s existing=%s",
                effective_session_id,
                requested_skill_list,
                existing_skills,
            )
            from agent.skill_commands import build_preloaded_skills_prompt

            skill_prompt, loaded_skills, missing_skills = build_preloaded_skills_prompt(
                effective_skill_identifiers,
                task_id=effective_session_id,
            )
            _chat_diag(
                "api chat turn loaded skills: effective_session=%s loaded=%s missing=%s prompt_chars=%d",
                effective_session_id,
                loaded_skills,
                missing_skills,
                len(skill_prompt or ""),
            )
            if loaded_skills != existing_skills:
                _write_api_chat_skills(session_db, effective_session_id, loaded_skills)

        _chat_diag(
            "api chat turn building agent: effective_session=%s",
            effective_session_id,
        )
        extra_toolsets = None
        if _normalize_toolsets(toolsets) is None:
            extra_toolsets = []
            if loaded_skills:
                extra_toolsets.append("skills")
            if clarify_callback is not None:
                extra_toolsets.append("clarify")
            if not extra_toolsets:
                extra_toolsets = None
        agent = _build_agent(
            model=model,
            provider=provider,
            toolsets=explicit_toolsets,
            use_config_toolsets=use_config_toolsets,
            session_db=session_db,
            session_id=effective_session_id,
            platform="api",
            extra_toolsets=extra_toolsets,
            ephemeral_system_prompt=skill_prompt or None,
        )
        _chat_diag(
            "api chat turn built agent: effective_session=%s agent_session=%s provider=%s model=%s api_mode=%s",
            effective_session_id,
            getattr(agent, "session_id", None) or "",
            getattr(agent, "provider", None) or "",
            getattr(agent, "model", None) or "",
            getattr(agent, "api_mode", None) or "",
        )

        llm_started = time.monotonic()
        _chat_diag(
            "api chat turn running agent conversation: effective_session=%s history_messages=%d",
            effective_session_id,
            len(conversation_history),
        )
        result = agent.run_conversation(
            message,
            conversation_history=conversation_history,
        )
        _chat_diag(
            "api chat turn agent conversation returned: effective_session=%s elapsed_s=%.3f",
            effective_session_id,
            time.monotonic() - llm_started,
        )
        response = ""
        if isinstance(result, dict):
            response = result.get("final_response") or ""
        elif result is not None:
            response = str(result)

        final_session_id = getattr(agent, "session_id", None) or effective_session_id
        if loaded_skills and final_session_id != effective_session_id:
            _write_api_chat_skills(session_db, final_session_id, loaded_skills)
        try:
            message_count = len(
                session_db.get_messages_as_conversation(
                    final_session_id,
                    include_ancestors=True,
                )
            )
        except Exception:
            message_count = len(conversation_history)

        return ChatTurnResult(
            session_id=final_session_id,
            response=response,
            message_count=message_count,
            loaded_skills=loaded_skills,
            missing_skills=missing_skills,
        )
    except Exception:
        _chat_diag(
            "api chat turn failed: requested_session=%s elapsed_s=%.3f",
            requested_session_id or "<new>",
            time.monotonic() - started,
            exc_info=True,
        )
        raise
    finally:
        try:
            session_db.close()
        except Exception:
            pass
        _chat_diag(
            "api chat turn cleanup done: requested_session=%s elapsed_s=%.3f",
            requested_session_id or "<new>",
            time.monotonic() - started,
        )


def run_chat_turn_stream(
    message: str,
    *,
    event_callback: ChatStreamCallback,
    session_id: Optional[str] = None,
    model: Optional[str] = None,
    provider: Optional[str] = None,
    toolsets: object = None,
    skills: object = None,
    attachments: object = None,
    message_id: Optional[str] = None,
    agent_ref: Optional[list[object]] = None,
    clarify_callback: Optional[Callable[[str, Optional[list[str]]], str]] = None,
) -> ChatTurnResult:
    """Run one DB-backed chat turn and emit Hermes-native stream events."""
    started = time.monotonic()
    requested_session_id = (session_id or "").strip()
    requested_skills = _normalize_skills(skills)
    message_id = message_id or f"msg_{uuid.uuid4().hex}"

    def emit(name: str, payload: dict[str, Any] | None = None) -> None:
        try:
            event_callback(name, payload or {})
        except Exception:
            logger.debug("api chat stream event callback failed", exc_info=True)

    def emit_thinking(session: str, text: str) -> None:
        emit(
            "thinking.delta",
            {
                "session_id": session,
                "message_id": message_id,
                "text": text,
            },
        )

    _chat_diag(
        "api chat stream turn start: requested_session=%s message_chars=%d model_override=%s provider_override=%s toolsets_explicit=%s skills_explicit=%s",
        requested_session_id or "<new>",
        len(message) if isinstance(message, str) else -1,
        bool((model or "").strip()),
        bool((provider or "").strip()),
        _normalize_toolsets(toolsets) is not None,
        requested_skills is not None,
    )

    if not isinstance(message, str) or not message.strip():
        raise ChatTurnError("message must not be empty", status_code=400)

    env_model_early = os.getenv("HERMES_INFERENCE_MODEL", "").strip()
    if provider and not ((model or "").strip() or env_model_early):
        raise ChatTurnError(
            "--provider requires --model (or HERMES_INFERENCE_MODEL)",
            status_code=400,
        )

    explicit_toolsets, toolsets_error = _validate_explicit_toolsets(toolsets)
    if toolsets_error:
        raise ChatTurnError(toolsets_error.strip(), status_code=400)
    use_config_toolsets = _normalize_toolsets(toolsets) is None

    os.environ["HERMES_YOLO_MODE"] = "1"
    os.environ["HERMES_ACCEPT_HOOKS"] = "1"

    session_db = _create_session_db_for_oneshot()
    if session_db is None:
        raise ChatTurnError("session database is not available", status_code=500)

    try:
        if requested_session_id:
            effective_session_id = session_db.resolve_resume_session_id(
                requested_session_id
            )
        else:
            effective_session_id = f"api_{uuid.uuid4().hex}"

        emit(
            "run.started",
            {
                "session_id": effective_session_id,
                "message_id": message_id,
            },
        )
        emit(
            "message.started",
            {
                "session_id": effective_session_id,
                "message_id": message_id,
                "role": "assistant",
            },
        )
        emit_thinking(effective_session_id, "正在恢复会话上下文...")

        conversation_history = session_db.get_messages_as_conversation(
            effective_session_id,
            include_ancestors=True,
        )

        existing_skills = _read_api_chat_skills(session_db, effective_session_id)
        requested_skill_list = requested_skills or []
        effective_skill_identifiers = list(existing_skills)
        for name in requested_skill_list:
            if name not in effective_skill_identifiers:
                effective_skill_identifiers.append(name)

        skill_prompt = ""
        loaded_skills: list[str] = []
        missing_skills: list[str] = []
        if effective_skill_identifiers:
            emit_thinking(
                effective_session_id,
                "正在加载 skill: " + ", ".join(effective_skill_identifiers),
            )
            from agent.skill_commands import build_preloaded_skills_prompt

            skill_prompt, loaded_skills, missing_skills = build_preloaded_skills_prompt(
                effective_skill_identifiers,
                task_id=effective_session_id,
            )
            if loaded_skills != existing_skills:
                _write_api_chat_skills(session_db, effective_session_id, loaded_skills)

        emit_thinking(effective_session_id, "正在初始化模型与工具...")

        def on_delta(text: str) -> None:
            if text:
                emit(
                    "assistant.delta",
                    {
                        "session_id": effective_session_id,
                        "message_id": message_id,
                        "delta": text,
                    },
                )

        def on_reasoning(text: str) -> None:
            if text:
                emit(
                    "reasoning.delta",
                    {
                        "session_id": effective_session_id,
                        "message_id": message_id,
                        "delta": text,
                    },
                )

        def on_thinking(text: str) -> None:
            emit(
                "thinking.delta",
                {
                    "session_id": effective_session_id,
                    "message_id": message_id,
                    "text": text or "",
                },
            )

        def on_tool_progress(
            event_type: str,
            tool_name: str = None,
            preview: str = None,
            args=None,
            **kwargs,
        ) -> None:
            if event_type == "tool.started":
                emit(
                    "tool.started",
                    {
                        "session_id": effective_session_id,
                        "tool_call_id": kwargs.get("tool_call_id"),
                        "tool_name": tool_name,
                        "args": args,
                        "preview": preview,
                    },
                )
            elif event_type == "tool.completed" and kwargs.get("is_error"):
                emit(
                    "tool.failed",
                    {
                        "session_id": effective_session_id,
                        "tool_call_id": kwargs.get("tool_call_id"),
                        "tool_name": tool_name,
                        "error": _tool_result_preview(kwargs.get("result")),
                    },
                )
            elif event_type == "reasoning.available":
                emit(
                    "reasoning.delta",
                    {
                        "session_id": effective_session_id,
                        "message_id": message_id,
                        "delta": preview or "",
                    },
                )

        def on_tool_complete(
            tool_call_id: str,
            tool_name: str,
            args,
            result,
        ) -> None:
            emit(
                "tool.completed",
                {
                    "session_id": effective_session_id,
                    "tool_call_id": tool_call_id,
                    "tool_name": tool_name,
                    "result_preview": _tool_result_preview(result),
                },
            )

        def on_tool_gen(tool_name: str) -> None:
            if tool_name:
                emit(
                    "tool.started",
                    {
                        "session_id": effective_session_id,
                        "tool_call_id": None,
                        "tool_name": tool_name,
                        "args": None,
                        "preview": "generating tool call",
                    },
                )

        extra_toolsets = None
        if loaded_skills and _normalize_toolsets(toolsets) is None:
            extra_toolsets = ["skills"]
        agent = _build_agent(
            model=model,
            provider=provider,
            toolsets=explicit_toolsets,
            use_config_toolsets=use_config_toolsets,
            session_db=session_db,
            session_id=effective_session_id,
            platform="api",
            extra_toolsets=extra_toolsets,
            ephemeral_system_prompt=skill_prompt or None,
            stream_delta_callback=on_delta,
            reasoning_callback=on_reasoning,
            thinking_callback=on_thinking,
            tool_progress_callback=on_tool_progress,
            tool_complete_callback=on_tool_complete,
            tool_gen_callback=on_tool_gen,
            clarify_callback=clarify_callback,
        )
        if agent_ref is not None:
            agent_ref[:] = [agent]

        emit_thinking(effective_session_id, "正在请求模型分析...")
        result = agent.run_conversation(
            _message_with_image_attachments(message, attachments),
            conversation_history=conversation_history,
        )
        response = ""
        if isinstance(result, dict):
            response = result.get("final_response") or ""
        elif result is not None:
            response = str(result)

        final_session_id = getattr(agent, "session_id", None) or effective_session_id
        if loaded_skills and final_session_id != effective_session_id:
            _write_api_chat_skills(session_db, final_session_id, loaded_skills)
        try:
            message_count = len(
                session_db.get_messages_as_conversation(
                    final_session_id,
                    include_ancestors=True,
                )
            )
        except Exception:
            message_count = len(conversation_history)

        emit(
            "assistant.completed",
            {
                "session_id": final_session_id,
                "message_id": message_id,
                "content": response,
                "message_count": message_count,
                "loaded_skills": loaded_skills,
                "missing_skills": missing_skills,
            },
        )
        return ChatTurnResult(
            session_id=final_session_id,
            response=response,
            message_count=message_count,
            loaded_skills=loaded_skills,
            missing_skills=missing_skills,
        )
    except Exception:
        _chat_diag(
            "api chat stream turn failed: requested_session=%s elapsed_s=%.3f",
            requested_session_id or "<new>",
            time.monotonic() - started,
            exc_info=True,
        )
        raise
    finally:
        if agent_ref is not None:
            agent_ref[:] = []
        try:
            session_db.close()
        except Exception:
            pass
        _chat_diag(
            "api chat stream turn cleanup done: requested_session=%s elapsed_s=%.3f",
            requested_session_id or "<new>",
            time.monotonic() - started,
        )


def _oneshot_clarify_callback(question: str, choices=None) -> str:
    """Clarify is disabled in oneshot mode — tell the agent to pick a
    default and proceed instead of stalling or erroring."""
    if choices:
        return (
            f"[oneshot mode: no user available. Pick the best option from "
            f"{choices} using your own judgment and continue.]"
        )
    return (
        "[oneshot mode: no user available. Make the most reasonable "
        "assumption you can and continue.]"
    )
