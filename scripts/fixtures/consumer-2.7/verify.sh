#!/usr/bin/env bash
# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/16
# @version 2.8.0
# 复用已提交的 2.7 宿主源码验证 2.8 候选，避免把迁移修改混进升级检查。
set -euo pipefail
cd "$(dirname "$0")/../../.."
repository=${1:?请指定渠道形态候选仓库的绝对路径}
version=$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)
[[ "$version" == 2.8.* ]] || { echo '此演练仅适用于 2.8 候选' >&2; exit 1; }

host=scripts/fixtures/consumer-2.7
if ! git ls-files --error-unmatch "$host/src" >/dev/null 2>&1 || [[ -n $(git status --porcelain -- "$host") ]]; then
    echo '2.7 宿主夹具必须保持已提交原样' >&2
    exit 1
fi
for old_host in 2.4 2.6; do
    path="scripts/fixtures/consumer-$old_host"
    if [[ $(git rev-parse "HEAD:$path") != $(git rev-parse "2.7.0:$path") || -n $(git status --porcelain -- "$path") ]]; then
        echo "旧宿主与 2.7 发布基线不一致：$path" >&2
        exit 1
    fi
done

run_host() {
    local path="scripts/fixtures/consumer-$1"
    shift
    bash gradlew -p "$path" -PduskVersion="$version" -PduskRepository="$repository" \
        testDebugUnitTest assembleDebug "$@" --no-daemon --stacktrace
}

# 2.4 旧宿主只改候选版本与仓库来源；2.6/2.7 另验证聚合和直接双坐标。
run_host 2.4
for host_version in 2.6 2.7; do
    for aggregate in true false; do
        run_host "$host_version" -PduskAggregate="$aggregate" assembleRelease \
            verifySingleCoordinate reportPomDependencies verifyConsumerProguard verifyR8Trimming
    done
done
