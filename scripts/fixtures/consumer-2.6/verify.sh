#!/usr/bin/env bash
# 复用原宿主，只有仓库位置、版本和聚合入口开关由外部传入。
set -euo pipefail
cd "$(dirname "$0")/../../.."
repository=${1:?请指定渠道形态候选仓库的绝对路径}
version=$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)
[[ "$version" == 2.6.* ]] || { echo '此演练仅适用于 2.6 候选' >&2; exit 1; }

# 直接绑定正式标签的目录对象，浅克隆也能检查。旧版仅允许仓库解析配置随渠道形态变化。
check_host() {
    local path="scripts/fixtures/consumer-$1" expected=$2
    if [[ $(git rev-parse "HEAD:$path") != "$expected" || -n $(git status --porcelain -- "$path") ]]; then
        echo "旧宿主与发布基线不一致 $path" >&2
        exit 1
    fi
}
check_host 2.4/src 4fb49a2a8a2f9f1199fd37f19ad34535e8886a9e
check_host 2.5 747fe8b6fd713b655e8df93e6329e26e1a550857

run_host() {
    local host=$1
    shift
    bash gradlew -p "scripts/fixtures/consumer-$host" -PduskVersion="$version" \
        -PduskRepository="$repository" testDebugUnitTest assembleDebug "$@" --no-daemon --stacktrace
}
run_host 2.4
for aggregate in true false; do
    run_host 2.5 -PduskAggregate="$aggregate" assembleRelease verifySingleCoordinate \
        reportPomDependencies verifyConsumerProguard verifyR8Trimming
done
