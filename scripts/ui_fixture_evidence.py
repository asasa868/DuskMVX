"""严格核验跨平台界面消费证据，供持续集成与发布门禁共用。"""

import argparse
import hashlib
import json
import re
import shutil
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
SUITES = {'core': {'UiCoreContractTest': ['defaultPaletteIsNeutralAndMeetsContrast',
                                 'defaultThemeIsOpaqueAndGlassThemeTogglesAndNestsOff'],
          'UiCoreInteractionTest': ['pageTemplateContentRemainsVisibleAboveBottomBar',
                                    'plainButtonAcceptsKeyboardActivation',
                                    'glassButtonAcceptsKeyboardActivation',
                                    'controlsKeepSemanticsTouchAndRtlLargeText'],
          'UiCoreScopeAccessibilityTest': ['trueNestedGlassOffAndOnRestoreOuterPixels',
                                           'sameAllControlsRemainAccessibleAtBothLargeScalesWithoutOmission'],
          'UiCoreVisualTest': ['neutralLight',
                               'neutralDark',
                               'glassLight',
                               'glassDark',
                               'glassNestedOff',
                               'glassRtlLarge',
                               'formNeutralLight',
                               'settingsNeutralDark']},
 'studio': {'UiStudioInteractionTest': ['plainTabAndEnterActivateFocusedPublicControls',
                                        'glassTabAndEnterActivateFocusedPublicControls',
                                        'validationCanFailThenRecoverAndTabsKeepSelectionAndSemantics',
                                        'largeTextKeepsEveryControlAndNoTextOverflowInBothGlassModes'],
            'UiStudioPreviewTest': ['runtimeSwitchUpdatesPreviewAndExportWithoutLeakingToSiblings',
                                    'invalidConfigIsReportedThenCorrectionRendersAndExports',
                                    'dynamicUnavailableFallbackAndExplicitPaletteAreVisibleAndImmediate'],
            'UiStudioThemeContractTest': ['allStructuralCategoriesAffectRealComponentsAndTemplate',
                                          'nestedSkinsLegacyWrappersAndSiblingsRestoreSameTokens',
                                          'motionAndGlassConfigurationAffectPixelsAndReducedMotionSettlesImmediately',
                                          'accessibilityCannotBeWeakenedAndGlassNestingIsReal',
                                          'lowApiDynamicRequestFallsBackToCustomSkin',
                                          'glassDecisionMatrixChecksEveryFallbackIndependently',
                                          'changingCustomGlassBaseChangesActualButtonFill'],
            'UiStudioTokenExportTest': ['fullIndependentGoldensMatchEveryPathAndProduceEvidence',
                                        'bothSkinsBothModesRetainEveryCategoryAndRuntimeValue',
                                        'repeatLocaleAndTimeZoneKeepIdenticalCanonicalBytes',
                                        'parsersRejectWrongVersionDuplicateMissingUnknownAndInvalidReferences',
                                        'zerosAlphaEscapingAndFractionalPrecisionStayExplicit',
                                        'invalidPublicInputsFailExplicitly'],
            'UiStudioVisualTest': ['neutralLight',
                                   'neutralDark',
                                   'customLight',
                                   'customDark',
                                   'customGlassLight',
                                   'customGlassDark',
                                   'customNestedOff',
                                   'customRtlLarge',
                                   'customDensityCompact',
                                   'customDensityRegular',
                                   'customMotionEnabled',
                                   'customMotionReduced',
                                   'customGlassEffectsOff',
                                   'customGlassNoBackdrop',
                                   'customGlassScrolling',
                                   'customGlassHighContrast']}}
IMAGES = {'core': {'neutralLight': 'neutral-light',
          'neutralDark': 'neutral-dark',
          'glassLight': 'glass-light',
          'glassDark': 'glass-dark',
          'glassNestedOff': 'glass-nested-off',
          'glassRtlLarge': 'glass-rtl-large',
          'formNeutralLight': 'form-neutral-light',
          'settingsNeutralDark': 'settings-neutral-dark'},
 'studio': {'neutralLight': 'preview-neutral-light',
            'neutralDark': 'preview-neutral-dark',
            'customLight': 'preview-custom-light',
            'customDark': 'preview-custom-dark',
            'customGlassLight': 'preview-custom-glass-light',
            'customGlassDark': 'preview-custom-glass-dark',
            'customNestedOff': 'preview-custom-nested-off',
            'customRtlLarge': 'preview-custom-rtl-large',
            'customDensityCompact': 'preview-custom-density-compact',
            'customDensityRegular': 'preview-custom-density-regular',
            'customMotionEnabled': 'preview-custom-motion-enabled',
            'customMotionReduced': 'preview-custom-motion-reduced',
            'customGlassEffectsOff': 'preview-custom-glass-effects-off',
            'customGlassNoBackdrop': 'preview-custom-glass-no-backdrop',
            'customGlassScrolling': 'preview-custom-glass-scrolling',
            'customGlassHighContrast': 'preview-custom-glass-high-contrast'}}
CONFIGURATIONS = {"debugCompileClasspath", "debugRuntimeClasspath"}


class EvidenceError(ValueError):
    """证据缺失、损坏或内容不满足契约。"""


def require(condition, message):
    if not condition:
        raise EvidenceError(message)


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def read_json(path):
    def unique(pairs):
        result = {}
        for key, value in pairs:
            require(key not in result, "重复字段：" + key)
            result[key] = value
        return result
    result = json.loads(Path(path).read_text(encoding="utf-8"), object_pairs_hook=unique,
                        parse_constant=lambda value: require(False, "非法数字：" + value))
    require(isinstance(result, dict), "证据根节点必须为对象")
    return result


def tree_hashes(root):
    root = Path(root)
    result = {}
    for path in sorted(root.rglob("*")):
        require(not path.is_symlink(), "证据不得包含符号链接")
        if path.is_file() and path != root / "evidence.json":
            result[path.relative_to(root).as_posix()] = digest(path)
    require(result, "证据目录为空")
    return result


def junit(root, expected):
    """核验精确套件及用例集合，并检查汇总与实际节点一致。"""
    found, logs = {}, []
    paths = list(Path(root).rglob("TEST-*.xml"))
    require(paths, "缺少测试报告")
    for path in paths:
        document = ET.parse(path).getroot()
        require(document.tag in {"testsuite", "testsuites"}, "测试根节点非法")
        suites = [document] if document.tag == "testsuite" else list(document.findall("testsuite"))
        require(suites, "测试套件为空")
        if document.tag == "testsuites":
            for key in ("tests", "failures", "errors", "skipped"):
                if key in document.attrib:
                    require(int(document.get(key)) == sum(int(s.get(key, "0")) for s in suites), "汇总不一致")
        for suite in suites:
            name = suite.get("name", "")
            require(name in expected and name not in found, "额外或重复套件：" + name)
            cases = list(suite.findall("testcase"))
            names = [case.get("name") for case in cases]
            require(len(cases) > 0 and len(names) == len(set(names)), "零测试或重复用例")
            require(int(suite.get("tests", "0")) == len(cases), "测试数不匹配")
            require(all(suite.get(k) == "0" for k in ("failures", "errors", "skipped")), "失败、错误或跳过")
            require(not any(list(suite.iter(k)) for k in ("failure", "error", "skipped")), "隐藏失败或跳过")
            require(set(names) == set(expected[name]), "用例集合不匹配：" + name)
            require(all(case.get("classname") == name for case in cases), "用例身份不匹配")
            found[name] = sorted(names)
        logs.extend(element.text or "" for element in document.iter() if element.tag in {"system-out", "system-err"})
    require(set(found) == set(expected), "缺少必需套件")
    return found, "\n".join(logs)


def expected_suites(fixture, platform):
    prefix = "io.github.asasa868.duskmvx.fixture.ui" + fixture + "."
    return {prefix + name: cases for name, cases in SUITES[fixture].items()
            if name.endswith("VisualTest") == (platform == "windows")}


def dependency_evidence(path):
    """逐配置检查直接请求、传递边及归属，拒绝归档回退。"""
    text = Path(path).read_text(encoding="utf-8")
    require(text.startswith("mode=local-composite\n"), "依赖报告必须来自当前复合构建")
    require("includedBuild=" in text, "缺少复合构建身份")
    blocks = re.split(r"^configuration=", text, flags=re.M)[1:]
    found = set()
    for block in blocks:
        name, _, body = block.partition("\n")
        require(name in CONFIGURATIONS and name not in found, "配置集合错误")
        found.add(name)
        fields = {}
        for line in body.splitlines():
            key, sep, value = line.partition("=")
            if sep:
                require(key not in fields, "依赖字段重复")
                fields[key] = value
        require(fields.get("requestedDirectDusk") == "[io.github.asasa868:Dusk-ui]", "只允许直接请求当前界面库")
        require(fields.get("projects") == "[:, :dusk, :dusk-ui]", "依赖项目集合非法")
        require(fields.get("publishedDusk") == "[]", "回落已发布归档")
        ui, dusk = fields.get("uiIdentity", ""), fields.get("duskIdentity", "")
        build, sep, project = ui.partition("|")
        require(sep and build not in {"", ":"} and project == ":dusk-ui"
                and dusk == build + "|:dusk", "复合构建身份错误")
        edges = fields.get("resolvedEdges", "").removeprefix("[").removesuffix("]").split(", ")
        require(ui + "->" + dusk in edges, "缺少界面库到主库的传递边")
    require(found == CONFIGURATIONS, "缺少必需依赖配置")
    require(not re.search(r"(?:com.github.asasa868[^\s:]*|io.github.asasa868):[^\s:]+:[^\s]+", text),
            "依赖报告混入已发布坐标")
    return sorted(found)


def native_paths(node, prefix=""):
    require(isinstance(node, dict) and node, "令牌组为空")
    if "value" in node:
        require("type" in node, "令牌缺类型")
        return {prefix}
    result = set()
    for key, child in node.items():
        result.update(native_paths(child, prefix + "." + key if prefix else key))
    return result


def token_evidence(root):
    """导出必须与独立金样语义一致，并覆盖两个格式全部叶子。"""
    root = Path(root)
    golden = REPO / "scripts/fixtures/consumer-ui-studio/src/test/resources"
    generic = read_json(root / "tokens/skin-generic.json")
    native = read_json(root / "tokens/skin-tokens-studio.json")
    require(generic.get("schema") == "dusk.design-tokens" and type(generic.get("schemaVersion")) is int
            and generic["schemaVersion"] == 1, "通用令牌格式版本错误")
    require(generic == read_json(golden / "skin-generic.json"), "通用令牌与独立金样不一致")
    require(native == read_json(golden / "skin-tokens-studio.json"), "设计工具令牌与独立金样不一致")
    paths, native_ids = sorted(generic["tokens"]), sorted(native_paths(native))
    require(len(paths) == len(native_ids) == 158, "令牌叶子数量错误")
    report = read_json(root / "token-export.json")
    require(type(report.get("schemaVersion")) is int, "导出结论格式版本类型错误")
    expected = {"schemaVersion": 1, "skinId": generic["skinId"], "mode": generic["mode"],
                "independentGolden": True, "genericFormat": "dusk.design-tokens-v1",
                "nativeFormat": "tokens-studio-legacy", "genericPaths": paths, "nativePaths": native_ids,
                "genericSha256": digest(root / "tokens/skin-generic.json"),
                "nativeSha256": digest(root / "tokens/skin-tokens-studio.json"), "result": "passed"}
    require(report == expected, "令牌导出结论、覆盖路径或摘要错误")
    return expected


def visual_evidence(root, fixture, logs):
    root = Path(root)
    expected = {name + ".png" for name in IMAGES[fixture].values()}
    baselines = {p.name for p in (root / "baselines").glob("*.png")}
    require(baselines == expected, "截图基线集合不匹配")
    source = REPO / "scripts/fixtures" / ("consumer-ui-" + fixture) / "src/test/screenshots"
    require(all(digest(root / "baselines" / n) == digest(source / n) for n in expected), "基线摘要不匹配")
    results = []
    for path in sorted((root / "test-results/roborazzi/results").glob("*.json")):
        data = read_json(path)
        require(data.get("type") == "unchanged", "截图存在差异或为录制模式")
        name = data.get("golden_file_path", "").replace("\\", "/").rsplit("/", 1)[-1]
        require(name in expected, "额外截图比对")
        results.append(name)
    require(len(results) == len(expected) and set(results) == expected, "漏图或重复比对")
    compared = []
    for line in logs.splitlines():
        if "Roborazzi:" in line:
            names = re.findall(r"([a-zA-Z0-9_-]+[.]png)", line)
            require(names and set(names) <= expected and re.search(r"pixelDifferences=0(?:[, )]|$)", line)
                    and re.search(r"changed:\s*false\b", line), "日志存在额外或非零差异比对")
            compared.append(names[0])
    require(len(compared) == len(expected) and set(compared) == expected, "缺少逐图零差异日志或重复比对")
    if fixture == "studio":
        metadata = list((root / "visual").glob("*.json"))
        require({p.stem + ".png" for p in metadata} == expected, "缺少工作台逐图结论")
        for path in metadata:
            data = read_json(path)
            test, = [k for k, value in IMAGES[fixture].items() if value == path.stem]
            require(all(data.get(k) == v for k, v in {"name": path.stem, "test": "UiStudioVisualTest." + test,
                    "mode": "verify", "platform": "Windows", "api": 34, "locale": "en-US",
                    "timezone": "UTC", "width": 390, "height": 760, "result": "passed",
                    "baselineSha256": digest(root / "baselines" / (path.stem + ".png"))}.items()), "工作台视觉身份或模式错误")
    return sorted(results)


def summarize(root, fixture, platform, commit):
    root = Path(root)
    require(re.fullmatch(r"[0-9a-f]{40}", commit), "必须提供完整提交标识")
    hashes = tree_hashes(root)
    negatives = (root / "dependency-contract-negatives.txt").read_text(encoding="utf-8")
    require(set(negatives.splitlines()) == {"positive=passed", "direct-dusk=rejected", "published-ui=rejected",
            "example-project=rejected", "one-classpath-only=rejected", "missing-ui-edge=rejected", "wrong-build=rejected"},
            "缺少依赖契约正反例结论")
    cases, logs = junit(root / "test-results", expected_suites(fixture, platform))
    result = {"schemaVersion": 1, "commit": commit, "fixture": fixture, "platform": platform,
              "mode": "verify", "suites": cases, "tests": sum(map(len, cases.values())),
              "configurations": dependency_evidence(root / "dependencies.txt"), "sha256": hashes}
    if platform == "windows":
        result["images"] = visual_evidence(root, fixture, logs)
    elif fixture == "studio":
        result["tokens"] = token_evidence(root)
    return result


def validate(root, fixture, platform, commit):
    actual = summarize(root, fixture, platform, commit)
    recorded = read_json(Path(root) / "evidence.json")
    require(type(recorded.get("schemaVersion")) is int and recorded == actual, "平台、提交、模式或证据摘要不匹配")
    return actual


def collect(module, output, fixture, platform, commit):
    """复制独立构建证据后立即核验，只有通过才生成绑定清单。"""
    module, output = Path(module), Path(output)
    output.mkdir(parents=True, exist_ok=True)
    shutil.copytree(module / "build/test-results", output / "test-results", dirs_exist_ok=True)
    shutil.copytree(module / "build/reports/tests", output / "html", dirs_exist_ok=True)
    shutil.copy2(module / ("build/reports/consumer-ui-" + fixture + "-dependencies.txt"), output / "dependencies.txt")
    shutil.copy2(module / "build/reports/dependency-contract-negatives.txt", output / "dependency-contract-negatives.txt")
    if platform == "windows":
        shutil.copytree(module / "src/test/screenshots", output / "baselines", dirs_exist_ok=True)
        if fixture == "studio":
            shutil.copytree(module / "build/reports/ui-studio-visual", output / "visual", dirs_exist_ok=True)
    elif fixture == "studio":
        shutil.copytree(module / "build/outputs/ui-studio-tokens", output / "tokens", dirs_exist_ok=True)
        shutil.copy2(module / "build/reports/consumer-ui-studio-token-export.json", output / "token-export.json")
    result = summarize(output, fixture, platform, commit)
    (output / "evidence.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", choices=SUITES)
    parser.add_argument("--platform", choices=("linux", "windows"))
    parser.add_argument("--runtime", action="store_true")
    parser.add_argument("--commit", required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--module", type=Path)
    args = parser.parse_args()
    if not args.runtime and (not args.fixture or not args.platform):
        parser.error("界面证据必须指定夹具与平台")
    try:
        if args.runtime:
            result = (collect_runtime(args.module, args.output, args.commit) if args.module
                      else validate_runtime(args.output, args.commit))
        else:
            result = (collect(args.module, args.output, args.fixture, args.platform, args.commit) if args.module
                      else validate(args.output, args.fixture, args.platform, args.commit))
        print(json.dumps(result, ensure_ascii=False))
        return 0
    except (OSError, ValueError, TypeError, KeyError, ET.ParseError) as error:
        print("界面消费证据校验失败：" + str(error), file=sys.stderr)
        return 1


RUNTIME_SUITES = {'debug': {'com.lzq.dusk.debug.observe.RuntimeContractGapTest': ['panelHasExplicitComposableEntry',
                                                                 'snapshotHasMonotonicTimestamp',
                                                                 'statesDistinguishMissingFromZero',
                                                                 'roomOrderRegistrationHasFrozenSignature'],
           'com.lzq.dusk.debug.observe.RuntimeNetworkSnapshotTest': ['disabledInstallRejectsInFlightCompletion',
                                                                     'resetRejectsInFlightCompletion',
                                                                     'reinstallationRejectsOldInFlightCompletion',
                                                                     'reinstallationClearsRecordsAndRejectsPreviousObserver',
                                                                     'bufferTracksUtf8PayloadEvictionAndClear',
                                                                     'bufferEvictsOldestRecordsWhenPayloadBudgetExceeded',
                                                                     'recordsFreezeExternalHeaderMaps',
                                                                     'captureConfigurationKeepsExistingBoundsAndDisabledStateClears',
                                                                     'uncreatedNetworkSnapshotDoesNotInvokeProviderOrIncrementCreationCount',
                                                                     'createdClientWithoutCacheReportsNullCacheSizes',
                                                                     'flagsSnapshotOnlyReadsExistingInstanceAndNeverRefreshes'],
           'com.lzq.dusk.debug.observe.RuntimePanelRenderingTest': ['fourPartitionsRenderAndLocalValuesResetToHiddenOnBackground',
                                                                    'disablingDebugImmediatelyRemovesEntry'],
           'com.lzq.dusk.debug.observe.RuntimePerformanceSourceTest': ['publicationWaitsHalfSecondAndDoesNotFollowFrameRate',
                                                                       'structurallyEqualSnapshotsKeepThePublishedReference',
                                                                       'activeWindowWithoutFramesHasZeroFpsAfterElapsedTime',
                                                                       'fpsUsesWallClockForSixtyNinetyAndOneHundredTwentyHertz',
                                                                       'bucketsKeepOnlyOneHundredTwentyHalfSeconds',
                                                                       'frameBucketsKeepNumericMeanMaximumAndJank',
                                                                       'malformedNegativeAndNonFiniteFramesAreDiscarded',
                                                                       'veryLargeFiniteDurationsKeepFiniteMean',
                                                                       'alertsKeepLastOneHundredWithSeparateLifetimeCounts',
                                                                       'unknownBusinessPropertiesAndMalformedAlertsAreNotRetained',
                                                                       'existingSlowFrameCallbackFeedsTheWindowWithoutAnotherMonitor',
                                                                       'consentRevocationClearsWindowImmediatelyAndRejectsLateCallbacks',
                                                                       'revokeAndRestoreBetweenReadsCannotResurfaceThrottledData',
                                                                       'disablingDebugClearsWindowAndRejectsCallbacks',
                                                                       'telemetryDisableAndFrameSwitchHaveExplicitInactiveState',
                                                                       'pauseAndCloseClearOnlyTheLocalWindow',
                                                                       'leavingOldPanelDoesNotEraseNewPanelsWindow',
                                                                       'missingTelemetryDoesNotPretendToHaveZeroFps',
                                                                       'disablingDebugDoesNotDisableConsentedBusinessTelemetry',
                                                                       'telemetryStatusReadsHaveNoEngineOrConsentSideEffectsAndResetClearsSamples'],
           'com.lzq.dusk.debug.observe.RuntimeSnapshotLoaderTest': ['unknownValuesRemainUnknownAndAllValuesAreMasked',
                                                                    'changedSnapshotPublishesAndIdenticalSnapshotKeepsIdentity',
                                                                    'sectionFailurePreservesOtherSuccessAndDropsExceptionMessage',
                                                                    'duplicateRefreshDoesNotStartAnotherRead',
                                                                    'timeoutIsErrorInsteadOfSuccessfulEmptyPartition',
                                                                    'leavingCancelsReadAndClearDiscardsSensitiveData',
                                                                    'disabledDebugDoesNotCallProvider',
                                                                    'fileStatisticsOnlyCountControlledNamesAndDoNotMutateFiles',
                                                                    'missingDirectoryIsNotInitializedAndEntryFailureIsPartial'],
           'com.lzq.dusk.storage.plugin.RuntimeLocalDataTest': ['loadDoesNotInitializeUnregisteredStorage',
                                                                'missingPluginAndDisabledDebugHaveDistinctStates',
                                                                'registeredUnopenedDatabaseStaysUnopened',
                                                                'rowsPreserveNullAndOnlyExposeBlobLength',
                                                                'platformMetadataIsExcludedBeforeReadingBusinessTables',
                                                                'emptyTableHasKnownZeroAndNoRecentRows',
                                                                'recentRowsUseDescendingColumnAndPrimaryKeyTieBreaker',
                                                                'compositePrimaryKeyProvidesStableTieBreaks',
                                                                'missingPrimaryKeyDoesNotPretendRowsAreRecent',
                                                                'invalidOrderIsNotSqlAndDoesNotChangeData',
                                                                'quotedIdentifiersAreValidatedAgainstMetadata',
                                                                'registrationIsMemoryOnlyAndResetClearsOrder',
                                                                'disabledRegistrationIsIgnored',
                                                                'largeTableCountIsIndependentFromBoundedPreview',
                                                                'countsRetainLongPrecision',
                                                                'longRowsAndColumnNamesAreTruncatedWithoutLosingNulls',
                                                                'databaseAndTableListsAreBounded',
                                                                'dataStoreEntriesRetainTypesAndBoundKeysAndValues',
                                                                'dataStoreListAndEntriesHaveIndependentBounds',
                                                                'emptyPreferencesAreAvailableButMissingFirstEmissionIsAnError',
                                                                'dataStoreFailureIsClassifiedWithoutLeakingExceptionText',
                                                                'dataStoreTimeoutPreservesAlreadyLoadedStores',
                                                                'callerCancellationStopsDataStoreCollection',
                                                                'roomTimeoutCancelsUnderlyingQueryAndKeepsPreview',
                                                                'callerCancellationCancelsRoomSignal',
                                                                'nonCooperativeDriverCannotGrowUnboundedWorkOrHoldCancelledCallers',
                                                                'roomTimeoutReturnsBeforeNonCooperativeDriverFinishes',
                                                                'invalidTableIntentNeverBecomesQueryText',
                                                                'oversizedColumnListsAreUnsupportedRatherThanUnbounded',
                                                                'failedTableDoesNotDiscardAnotherTable',
                                                                'unsupportedQueriesAreExplicitAndDoNotAffectOtherPartition',
                                                                'closedDatabaseIsNotReopened',
                                                                'resetDuringLoadDiscardsValuesFromPreviousGeneration'],
           'com.lzq.dusk.telemetry.TelemetryAlertsTest': ['alertsRespectThresholdAndConsent']},
 'release': {'com.lzq.dusk.debug.RuntimeReleaseIsolationTest': ['explicitDevelopmentConfigurationCannotActivateRuntimePanel'],
             'com.lzq.dusk.telemetry.TelemetryAlertsTest': ['alertsRemainDisabledWithThresholdAndConsent']}}


def summarize_runtime(root, commit):
    """独立主库宿主的两个变体与调试观测、发布零激活报告缺一不可。"""
    root = Path(root)
    require(re.fullmatch(r"[0-9a-f]{40}", commit), "必须提供完整提交标识")
    hashes = tree_hashes(root)
    suites = {}
    for variant, expected in RUNTIME_SUITES.items():
        suites[variant], _ = junit(root / "test-results" / variant, expected)
        text = (root / (variant + "-dependencies.txt")).read_text(encoding="utf-8")
        require(variant + "RuntimeClasspath" in text, "宿主依赖配置不匹配")
        require(re.search(r"io[.]github[.]asasa868:Dusk -> project [^\s]*:dusk\b", text), "宿主没有消费当前主库")
        require(not re.search(r"Dusk-ui|dusk-ui|examples|com[.]github[.]asasa868|io[.]github[.]asasa868:Dusk:", text),
                "独立宿主混入界面库、示例或归档")
        apks = list((root / "apk" / variant).glob("*.apk"))
        require(len(apks) == 1, "宿主变体缺少唯一安装包")
        try:
            with zipfile.ZipFile(apks[0]) as archive:
                require(archive.read("AndroidManifest.xml") and archive.read("classes.dex"), "宿主安装包为空")
        except (zipfile.BadZipFile, KeyError) as error:
            raise EvidenceError("宿主安装包格式错误") from error
    return {"schemaVersion": 1, "commit": commit, "platform": "linux", "result": "passed",
            "suites": suites, "sha256": hashes}


def validate_runtime(root, commit):
    result = summarize_runtime(root, commit)
    recorded = read_json(Path(root) / "evidence.json")
    require(type(recorded.get("schemaVersion")) is int and recorded == result, "运行观测提交或证据摘要不匹配")
    return result


def collect_runtime(module, output, commit):
    module, output = Path(module), Path(output)
    output.mkdir(parents=True, exist_ok=True)
    for variant, expected in RUNTIME_SUITES.items():
        target = output / "test-results" / variant
        target.mkdir(parents=True, exist_ok=True)
        for name in expected:
            source = REPO / "dusk/build/test-results" / ("test" + variant.title() + "UnitTest") / ("TEST-" + name + ".xml")
            shutil.copy2(source, target / source.name)
        shutil.copytree(module / "build/outputs/apk" / variant, output / "apk" / variant, dirs_exist_ok=True)
        shutil.copy2(module / "build/reports" / (variant + "-dependencies.txt"), output / (variant + "-dependencies.txt"))
    result = summarize_runtime(output, commit)
    (output / "evidence.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return result


if __name__ == "__main__":
    sys.exit(main())
