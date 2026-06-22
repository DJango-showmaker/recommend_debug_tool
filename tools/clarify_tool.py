#!/usr/bin/env python3
"""
Clarify Tool Module - Interactive Clarifying Questions

Allows the agent to present structured multiple-choice questions or open-ended
prompts to the user. In CLI mode, choices are navigable with arrow keys. On
messaging platforms, choices are rendered as a numbered list.

The actual user-interaction logic lives in the platform layer (cli.py for CLI,
gateway/run.py for messaging). This module defines the schema, validation, and
a thin dispatcher that delegates to a platform-provided callback.
"""

import json
import re
from typing import Any, List, Optional, Callable


# Maximum number of predefined choices the agent can offer.
# A 5th "Other (type your answer)" option is always appended by the UI.
MAX_CHOICES = 4


def _extract_embedded_choices(question: str, choices: Optional[List[str]]) -> tuple[str, Optional[List[str]]]:
    """Normalize ad-hoc numbered lists in `question` into structured choices.

    If the model forgot to pass `choices` but embedded a 1)/2)/3) list inside
    the question text, lift those lines into the `choices` field so every UI
    receives a structured clarify payload from the backend.
    """
    if choices:
        return question, choices

    lines = [line.strip() for line in question.splitlines() if line.strip()]
    if not lines:
        return question, choices

    prompt_lines: List[str] = []
    inferred_choices: List[str] = []
    for line in lines:
        match = re.match(r"^(?:\d+[\)\.、]|[-*+])\s*(.+)$", line)
        if match and match.group(1).strip():
            inferred_choices.append(match.group(1).strip())
        else:
            prompt_lines.append(line)

    if len(inferred_choices) < 2:
        return question, choices

    normalized_question = "\n".join(prompt_lines).strip() or question
    return normalized_question, inferred_choices[:MAX_CHOICES]


def clarify_tool(
    question: str,
    choices: Optional[List[str]] = None,
    callback: Optional[Callable] = None,
) -> Any:
    """
    Ask the user a question, optionally with multiple-choice options.

    Args:
        question: The question text to present.
        choices:  Up to 4 predefined answer choices. When omitted the
                  question is purely open-ended.
        callback: Platform-provided function that handles the actual UI
                  interaction. Signature: callback(question, choices) -> str.
                  Injected by the agent runner (cli.py / gateway).

    Returns:
        JSON string with the user's response.
    """
    if not question or not question.strip():
        return tool_error("Question text is required.")

    question = question.strip()

    # Validate and trim choices
    if choices is not None:
        if not isinstance(choices, list):
            return tool_error("choices must be a list of strings.")
        choices = [str(c).strip() for c in choices if str(c).strip()]
        if len(choices) > MAX_CHOICES:
            choices = choices[:MAX_CHOICES]
        if not choices:
            choices = None  # empty list → open-ended

    question, choices = _extract_embedded_choices(question, choices)

    if callback is None:
        return json.dumps(
            {"error": "Clarify tool is not available in this execution context."},
            ensure_ascii=False,
        )

    try:
        user_response = callback(question, choices)
    except Exception as exc:
        return json.dumps(
            {"error": f"Failed to get user input: {exc}"},
            ensure_ascii=False,
        )

    # Platform callbacks may return either a plain string answer or a dict
    # ``{"text": str, "attachments": [...]}`` carrying image data URLs. When
    # images are present, wrap the result in a multimodal envelope so the
    # agent's tool-executor forwards them as image_url parts to the model.
    answer_text = ""
    attachments: List[dict] = []
    if isinstance(user_response, dict):
        answer_text = str(user_response.get("text") or "").strip()
        raw_atts = user_response.get("attachments")
        if isinstance(raw_atts, list):
            attachments = [a for a in raw_atts if isinstance(a, dict)]
    else:
        answer_text = str(user_response).strip()

    image_parts: List[dict] = []
    image_hints: List[str] = []
    for idx, raw in enumerate(attachments, start=1):
        mime = str(raw.get("mime_type") or raw.get("mimeType") or "").lower()
        kind = str(raw.get("type") or "").lower()
        if kind not in ("", "image") and not mime.startswith("image/"):
            continue
        url = str(raw.get("data_url") or raw.get("dataUrl") or raw.get("url") or "").strip()
        if not (url.startswith("data:image/") or url.startswith("http://") or url.startswith("https://")):
            continue
        name = str(raw.get("name") or f"image-{idx}").strip()
        image_parts.append({"type": "image_url", "image_url": {"url": url}})
        image_hints.append(f"[Image attached: {name}]")

    summary_response = answer_text
    if image_hints:
        summary_response = (summary_response + "\n" if summary_response else "") + "\n".join(image_hints)

    payload_obj = {
        "question": question,
        "choices_offered": choices,
        "user_response": summary_response,
    }
    text_payload = json.dumps(payload_obj, ensure_ascii=False)

    if image_parts:
        return {
            "_multimodal": True,
            "content": [{"type": "text", "text": text_payload}, *image_parts],
            "text_summary": text_payload,
        }

    return text_payload


def check_clarify_requirements() -> bool:
    """Clarify tool has no external requirements -- always available."""
    return True


# =============================================================================
# OpenAI Function-Calling Schema
# =============================================================================

CLARIFY_SCHEMA = {
    "name": "clarify",
    "description": (
        "Ask the user a question when you need clarification, feedback, or a "
        "decision before proceeding. Supports two modes:\n\n"
        "1. **Multiple choice** — provide up to 4 choices. The user picks one "
        "or types their own answer via a 5th 'Other' option.\n"
        "2. **Open-ended** — omit choices entirely. The user types a free-form "
        "response.\n\n"
        "Use this tool when:\n"
        "- The task is ambiguous and you need the user to choose an approach\n"
        "- You want post-task feedback ('How did that work out?')\n"
        "- You want to offer to save a skill or update memory\n"
        "- A decision has meaningful trade-offs the user should weigh in on\n\n"
        "Preferred interaction style:\n"
        "- Ask ONE question at a time\n"
        "- Prefer multiple choice first when the answer can be bucketed\n"
        "- Use open-ended mode only when the user must type a concrete value\n"
        "- Do NOT pack a checklist of many required fields into one question\n\n"
        "When this tool is available, do NOT ask the same question as plain "
        "assistant prose or ask the user to copy/fill a template instead.\n\n"
        "Do NOT use this tool for simple yes/no confirmation of dangerous "
        "commands (the terminal tool handles that). Prefer making a reasonable "
        "default choice yourself when the decision is low-stakes."
    ),
    "parameters": {
        "type": "object",
        "properties": {
            "question": {
                "type": "string",
                "description": "The question to present to the user.",
            },
            "choices": {
                "type": "array",
                "items": {"type": "string"},
                "maxItems": MAX_CHOICES,
                "description": (
                    "Up to 4 answer choices. Omit this parameter entirely to "
                    "ask an open-ended question. When provided, the UI "
                    "automatically appends an 'Other (type your answer)' option."
                ),
            },
        },
        "required": ["question"],
    },
}


# --- Registry ---
from tools.registry import registry, tool_error

registry.register(
    name="clarify",
    toolset="clarify",
    schema=CLARIFY_SCHEMA,
    handler=lambda args, **kw: clarify_tool(
        question=args.get("question", ""),
        choices=args.get("choices"),
        callback=kw.get("callback")),
    check_fn=check_clarify_requirements,
    emoji="❓",
)
