#!/bin/sh
# 等云析退出后，用准备好的新版本替换应用；替换失败时放回旧版本。
# 用法：mac-update.sh <旧进程 pid> <已安装的 .app> <暂存目录> <失败标记文件> <open 命令> <1=替换后重新打开> [数据目录]
# 暂存目录与应用在同一个卷上，里面的 new.app 是新版本；mv 因此只是改名。
trap '' HUP TERM

pid=$1; app=$2; staging=$3; failed=$4; opener=$5; relaunch=$6; data=$7

waited=0
while kill -0 "$pid" 2>/dev/null; do
    # 应用两分钟还没退出：放弃，什么都不动
    [ "$waited" -ge 1200 ] && { echo "timeout" > "$failed"; exit 1; }
    sleep 0.1
    waited=$((waited + 1))
done

open_app() {
    [ "$relaunch" = 1 ] || return 0
    if [ -n "$data" ]; then
        "$opener" -n --env "YUNX_DESKTOP_DATA_DIR=$data" "$app"
    else
        "$opener" -n "$app"
    fi
}

# 旧版本先改成一个看得见的名字：万一中途断电，用户还能在访达里找到并打开它
old="${app%.app}（更新前）.app"
[ -d "$app" ] && rm -rf "$old"

if [ -d "$staging/new.app" ] && mv "$app" "$old"; then
    if mv "$staging/new.app" "$app" && open_app; then
        rm -rf "$staging" "$old"
        exit 0
    fi
    # 新版本没放进去或打不开：移走它，放回旧版本
    [ -e "$app" ] && mv "$app" "$staging/broken.app"
    mv "$old" "$app" && rm -rf "$staging"
fi
echo "replace" > "$failed"
open_app
exit 1
