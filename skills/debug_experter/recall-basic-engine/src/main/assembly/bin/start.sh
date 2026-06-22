#!/bin/sh

if [ -f /home/admin/default_vm.sh ]; then
  source /home/admin/default_vm.sh
fi

# start.sh所在路径
SHDIR=$(cd "$(dirname "$0")"; pwd)
# 发布包路径
BASEDIR=$(cd $SHDIR/..; pwd)
cd $BASEDIR
echo "app name: $APP_NAME"
[[  $APP_NAME ]] || {
    export APP_NAME=jdos_${project.build.finalName}
}

# 应用启动日志路径一般建议用/export/Logs/
LOGDIR=/export/Logs/$APP_NAME

# 创建应用日志目录
if [ ! -d "$LOGDIR" ] ;then
    mkdir "$LOGDIR"
    if [ $? -ne 0 ] ;then
        echo "Cannot create $LOGDIR" >&2
        exit 1
    fi
fi

# 应用jar包和resources文件所在路径 最终也要包含在应用进程里，是获取进程的依据
CLASSPATH="$BASEDIR/resources/:$BASEDIR/lib/*"
# MAIN_MODULE根据不同应用自行配置
MAIN_MODULE=${mainClass}

#项目名
PROJECT_NAME=${project.name}
JAR_NAME=${project.build.finalName}.jar
#main方法所在jar
mv $JAR_NAME lib 2>/dev/null
MAIN_JAR="${BASEDIR}/lib/${JAR_NAME}"

echo current path:$BASEDIR

# 获取进程信息 用的是 java + $CLASSPATH 路径 防止被服务器上其他进程干扰
function get_pid
{
    pgrep -lf "java .* $CLASSPATH"
}

[[ -z $(get_pid) ]] || {
    echo "ERROR:  $APP_NAME already running" >&2
    exit 1
}

echo "Starting $APP_NAME ...."

ENV=${env}
# pfinder
PFINDER_URI="http://pfinder-master.jd.com/access/script"
if [ "$JDOS_ENV" == "test" ] || [ "$ENV" == "test" ] ;then
  PFINDER_URI="http://test.pfinder-master.jd.com/access/script"
fi
echo "pfinder: $PFINDER_URI"
curl -s $PFINDER_URI -o /tmp/pfinder.sh ; source /tmp/pfinder.sh || :

mkdir -p /export/Logs/gpirp/
mkdir -p /export/App/resources/conf/datasource

# 配置jvm参数
let cpu=$(cat /sys/fs/cgroup/cpu/cpu.cfs_quota_us)/$(cat /sys/fs/cgroup/cpu/cpu.cfs_period_us)
let mem=$(cat /sys/fs/cgroup/memory/memory.limit_in_bytes)/1024/1024
let jvmMem=$mem*2/3
jvmMem="${jvmMem}m"
let directMem=$mem/6
let MetaspaceSize=$mem/32
directMem="${directMem}m"
MetaspaceSizeMem="${MetaspaceSize}m"

if [[ -n "$ENV" && "$ENV" != "prod" ]]; then
  #jvmArgs="-XX:+UnlockExperimentalVMOptions -XX:+UseStringDeduplication -XX:+PrintFlagsFinal -Xmx$jvmMem -Xms$jvmMem -XX:+UseG1GC -XX:MaxMetaspaceSize=$MetaspaceSizeMem -XX:MaxDirectMemorySize=$directMem -XX:+DisableExplicitGC -XX:G1NewSizePercent=30 -XX:MaxGCPauseMillis=50 -XX:+CreateCoredumpOnCrash -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/export/Logs/ -Xlog:gc*:file=/export/Logs/gc.log:time:filecount=5:filesize=20m -XX:ErrorFile=/export/Logs/hs_err_pid%p.log"
  export JAVA_OPTS="-agentlib:jdwp=transport=dt_socket,address=*:5009,server=y,suspend=n $JAVA_OPTS"
fi
jvmArgs="-XX:+UnlockExperimentalVMOptions -XX:+UseStringDeduplication -XX:+PrintFlagsFinal -Xmx$jvmMem -Xms$jvmMem -XX:+UseZGC -XX:MaxMetaspaceSize=$MetaspaceSizeMem -XX:MaxDirectMemorySize=$directMem -XX:ParallelGCThreads=$(($cpu/2+2)) -XX:ConcGCThreads=$(($cpu/8+1)) -XX:+AlwaysPreTouch -XX:ReservedCodeCacheSize=256m -XX:InitialCodeCacheSize=256m -XX:InitiatingHeapOccupancyPercent=30 -XX:SoftRefLRUPolicyMSPerMB=0 -XX:+UseNUMA -XX:-UseBiasedLocking -XX:ZCollectionInterval=120 -XX:ZAllocationSpikeTolerance=5 -XX:+UnlockDiagnosticVMOptions -XX:-ZProactive -XX:GuaranteedSafepointInterval=0 -XX:+UseCountedLoopSafepoints -XX:LoopStripMiningIter=100 -XX:-OmitStackTraceInFastThrow -XX:+UseLargePages -XX:+UseHugeTLBFS -XX:+UseTransparentHugePages -XX:LargePageSizeInBytes=2m -Dorg.bytedeco.javacpp.maxPhysicalBytes=0 -Djmagick.systemclassloader=no -Dsun.misc.URLClassPath.disableJarChecking=true -Dsun.net.inetaddr.ttl=300 -Dsun.net.client.defaultReadTimeout=30000 -Dcom.mysql.cj.disableAbandonedConnectionCleanup=true -Djava.io.tmpdir=/export/tmp -Djava.awt.headless=true -Dfile.encoding=UTF-8 -Djava.security.egd=file:/dev/./urandom -Dnetworkaddress.cache.ttl=300 -Dio.netty.tryReflectionSetAccessible=true -XX:+CreateCoredumpOnCrash -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/export/Logs/ -Xlog:gc*=info,gc+heap=debug,gc+age=trace,safepoint:/export/Logs/gc-%t.log:time,level,tags:filecount=5,filesize=50m -XX:ErrorFile=/export/Logs/hs_err_pid%p.log"

function start_instance
{
    local count=0
    while true; do
      # 无需配置java路径 会自动使用应用在上线全局配置里选的java版本
      echo ""
      setsid java -server ${PFINDER_AGENT:-} $JAVA_OPTS $JAVA_TOOL_OPTIONS $jvmArgs -classpath "$CLASSPATH" -Dbasedir="$BASEDIR" -Dfile.encoding="UTF-8" ${MAIN_MODULE} > /dev/null 2>&1 &

      # 检查 setsid 的退出状态码
      if [[ $? -eq 0 ]]; then
        echo "$APP_NAME is up running :)"
        break
      else
        count=$((count + 1))
      fi
      # 检查重试次数是否超过最大值
      if [[ $count -ge 10 ]]; then
        echo "ERROR: starting up $APP_NAME has timed out" >&2
        break
      fi
      sleep 1
    done
}

start_instance

# 判断应用是否启动成功
[[ -n $(get_pid) ]] || {
    echo "ERROR: $APP_NAME failed to start" >&2
    exit 1
}