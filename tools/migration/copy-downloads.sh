#!/system/bin/sh
# 在手机内合并原版下载。无参数只预览，copy 才会写入。仅处理当前主用户的下载目录。
set -eu
mode=${1:-check}
case "$mode" in check|copy) ;; *) exit 2 ;; esac
fail() { echo "停止迁移：$1" >&2; exit 1; }

[ "$(am get-current-user)" = 0 ] || fail '请在手机主用户下运行'
old=com.a10miaomiao.bilimiao
new=com.a10miaomiao.bilimiao.music
pm path "$new" | grep -q '^package:' || fail '请先安装并打开一次改版'
src="/sdcard/Android/data/$old/download"
dst="/sdcard/Android/data/$new/download"
work="/sdcard/Android/data/$new/files"
[ -d "$src" ] && [ -r "$src" ] || fail '未找到原版下载目录，或设备没有允许电脑读取'
[ -d "$dst" ] && [ -d "$work" ] || fail '请先启动改版，等音乐库显示后再运行'
[ ! -L "$dst" ] && [ ! -L "$src" ] && [ ! -L "$work" ] || fail '下载目录异常'
found=0
existing=0
invalid=0
added=0
needed=0
for part in "$src"/*/*; do
    [ -d "$part" ] && [ ! -L "$part" ] && [ -f "$part/entry.json" ] || continue
    found=$((found + 1))
    albumDir=${part%/*}
    album=${albumDir##*/}
    name=${part##*/}
    if [ -L "$albumDir" ] || [ -L "$part/entry.json" ] ||
       ! printf '%s\n' "$album/$name" | grep -Eq '^([0-9]+/c_[0-9]+|s_[0-9]+/[0-9]+)$' ||
       ! grep -Eq '"is_completed"[[:space:]]*:[[:space:]]*true' "$part/entry.json"; then
        invalid=$((invalid + 1))
        continue
    fi
    dest="$dst/$album/$name"
    if [ -e "$dest" ] || [ -L "$dest" ] || [ -L "$dst/$album" ]; then
        existing=$((existing + 1))
        continue
    fi
    # 只处理由 entry.json 指定的画质目录，不读取任何账号文件。
    quality=$(sed -n 's/.*"type_tag"[[:space:]]*:[[:space:]]*"\([a-zA-Z0-9_-]*\)".*/\1/p' "$part/entry.json")
    if [ -z "$quality" ]; then
        quality=$(sed -n 's/.*"video_quality"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p' "$part/entry.json")
    fi
    media="$part/$quality"
    if [ -z "$quality" ] || [ ! -d "$media" ] || [ -L "$media" ] || [ ! -s "$media/index.json" ]; then
        invalid=$((invalid + 1))
        continue
    fi
    set -- "$quality/index.json"
    if [ -s "$media/video.m4s" ]; then
        set -- "$@" "$quality/video.m4s"
        if [ -s "$media/audio.m4s" ]; then
            set -- "$@" "$quality/audio.m4s"
        elif grep -Eq '"has_dash_audio"[[:space:]]*:[[:space:]]*true' "$part/entry.json"; then
            invalid=$((invalid + 1))
            continue
        fi
    else
        merged=
        for ext in mp4 hdmp4 m4v m4a flv flv720 webm mkv m4s ts; do
            if [ -s "$media/0.$ext" ]; then merged="$quality/0.$ext"; break; fi
        done
        if [ -z "$merged" ]; then invalid=$((invalid + 1)); continue; fi
        set -- "$@" "$merged"
    fi
    if [ -f "$part/danmaku.xml" ]; then set -- "$@" danmaku.xml; fi
    set -- "$@" entry.json
    for item in "$@"; do
        [ ! -L "$part/$item" ] && [ -f "$part/$item" ] || fail '下载中存在非普通文件'
    done
    if [ "$mode" = check ]; then
        size=$(du -sk "$part" | cut -f1)
        needed=$((needed + size))
        continue
    fi
    # 同一分 P 先写入专用临时目录，核对内容后再放入下载列表。中断后可从临时目录继续。
    stage="$work/.bilimiao-import-$album-$name"
    [ ! -L "$stage" ] && [ ! -L "$stage/$quality" ] || fail '暂存目录异常'
    mkdir -p "$stage/$quality" "$dst/$album" || fail '无法创建下载目录'
    for item in "$@"; do
        [ ! -L "$stage/$item" ] && [ ! -d "$stage/$item" ] || fail '暂存文件异常'
        if [ -f "$stage/$item" ] && cmp -s "$part/$item" "$stage/$item"; then continue; fi
        cp "$part/$item" "$stage/$item" || fail '复制失败，请查看剩余空间后重试'
        cmp -s "$part/$item" "$stage/$item" || fail '文件比对不一致，请暂停下载后重试'
    done
    mv -nT "$stage" "$dest" || fail '无法提交下载，请保留原版并重试'
    [ ! -d "$stage" ] || fail '目标已存在，已停止覆盖'
    added=$((added + 1))
    if [ $((added % 10)) -eq 0 ]; then echo "已复制并核对 $added 条"; fi
done
if [ "$mode" = check ]; then
    available=$(df -k "$dst" | tail -1 | awk '{print $4}')
    echo "原版 $found 条，已有 $existing 条，未完成或异常 $invalid 条，可新增 $((found - existing - invalid)) 条。"
    echo "预计额外使用 $((needed / 1024)) MB，设备空闲 $((available / 1024)) MB。"
    [ "$available" -gt "$((needed + 16384))" ] || fail '手机可用空间不足'
else
    echo "新增并逐文件核对 $added 条，跳过已有 $existing 条，未完成或异常 $invalid 条。"
    echo "在改版的「从原版迁移」中点「重新扫描」，或重新启动改版。"
fi
