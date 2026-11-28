"""Verify the current debug build before delivering a same-certificate upgrade."""
from pathlib import Path
import hashlib,json,os,re,shutil,subprocess,sys,zipfile
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1];artifacts=root/'artifacts'
config=(root/'app/build.gradle').read_text()
version=re.search(r"versionName '([^']+)'",config).group(1)
code=int(re.search(r'versionCode (\d+)',config).group(1));short=version.split('-')[0]
label=sys.argv[1] if len(sys.argv)>1 else '升级版'
assert 'BUILD SUCCESSFUL' in (artifacts/'android-build.log').read_text()
results=[ET.parse(path).getroot() for path in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
counts={key:sum(int(item.get(key,0)) for item in results) for key in ['tests','failures','errors','skipped']}
assert counts['tests']>0 and counts['failures']==counts['errors']==0
lint=ET.parse(root/'app/build/reports/lint-results-debug.xml').getroot()
assert not [item for item in lint if item.get('severity') in ['Error','Fatal']]
for name in ['browser-tests.log','ai-bridge-tests.log','notification-bridge-tests.log','game-news-tests.log','auto-watch-tests.log','performance-tests.log','calendar-tests.log','reply-experience-tests.log','ambient-tests.log','notes-tests.log','todo-folder-tests.log']+(['cloud-bridge-tests.log'] if 'drive-backup' in version else [])+(['web-search-tests.log'] if 'web-search' in version else []):
    log=(artifacts/name).read_text();assert 'PASS:' in log and 'Traceback' not in log,name
assert 'PASS:' in (artifacts/'places-tests.log').read_text() and 'Traceback' not in (artifacts/'places-tests.log').read_text()
assert 'PASS:' in (artifacts/'action-scale-isolation-tests.log').read_text() and 'Traceback' not in (artifacts/'action-scale-isolation-tests.log').read_text()
assert 'PASS:' in (artifacts/'thumbnail-placeholder-tests.log').read_text() and 'Traceback' not in (artifacts/'thumbnail-placeholder-tests.log').read_text()
assert 'PASS:' in (artifacts/'gif-ui-tests.log').read_text()
assert 'PASS:' in (artifacts/'action-library-tests.log').read_text() and 'Traceback' not in (artifacts/'action-library-tests.log').read_text()
assert 'PASS:' in (artifacts/'local-lines-tests.log').read_text()
subprocess.run(['node','--test',str(root/'tests/note-tags.test.js'),str(root/'tests/chat-time.test.js'),str(root/'tests/gif-action.test.js')],cwd=root,check=True)
subprocess.run([sys.executable,str(root/'tools/generate_local_sayings.py'),'--check'],cwd=root,check=True)
assert 'PASS:' in (artifacts/'wake-model-tests.log').read_text()
subprocess.run([sys.executable,str(root/'tools/check_wake_assets.py')],cwd=root,check=True)
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
with zipfile.ZipFile(apk) as package:
    if 'web-search' in version:assert 'assets/web-search.js' in package.namelist()
    assert 'assets/payments.js' not in package.namelist()
    assert 'assets/notifications.js' in package.namelist()
    assert 'assets/auto-watch.js' in package.namelist()
    assert 'assets/notes.js' in package.namelist()
    assert 'assets/note-tags.js' in package.namelist()
    if 'drive-backup' in version:
        assert 'assets/cloud.js' in package.namelist()
        # Uploaded desktop OAuth secrets must not be shipped. Do not print their values.
        for uploaded in Path('/workspace/attachments').rglob('client_secret_*.json'):
            try:
                config=json.loads(uploaded.read_text());secret=config.get('installed',config.get('web',{})).get('client_secret','')
            except Exception:
                continue
            if secret:
                for entry in package.namelist():
                    assert secret.encode() not in package.read(entry), 'Desktop client secret found in APK'

    for asset in (root/'app/src/main/assets').rglob('*'):
        if asset.is_file():assert package.read('assets/'+asset.relative_to(root/'app/src/main/assets').as_posix())==asset.read_bytes(),asset.name
    for name in package.namelist():
        if name.endswith('.dex'):
            data=package.read(name);assert b'Lcom/requiem/pet/Payment' not in data
    assert 'assets/mlkit_label_default_model/mobile_ica_8bit_with_metadata_tflite' in package.namelist(), 'Bundled local image model missing'
    assert 'assets/models_bundled/blazeface.tfl' in package.namelist(), 'Bundled face model missing'
    assert any('Hani_ctc/optical/conv_model.fb' in n for n in package.namelist()), 'Bundled Chinese OCR model missing'
    assert package.read('res/raw/reminder_chime.wav')==(root/'app/src/main/res/raw/reminder_chime.wav').read_bytes()
env={**os.environ,'JAVA_HOME':'/workspace/tooling/jdk17'}
build_tools=Path('/workspace/tooling/android-sdk/build-tools/35.0.0')
signed=subprocess.check_output([str(build_tools/'apksigner'),'verify','--verbose','--print-certs',str(apk)],env=env,text=True)
certificate='4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532'
assert certificate in signed,'Wrong upgrade certificate'
badging=subprocess.check_output([str(build_tools/'aapt'),'dump','badging',str(apk)],text=True)
assert f"versionCode='{code}'" in badging and f"versionName='{version}'" in badging and "name='com.requiem.pet'" in badging
manifest=subprocess.check_output([str(build_tools/'aapt'),'dump','xmltree',str(apk),'AndroidManifest.xml'],text=True)
assert 'PaymentListener' not in manifest
assert 'PetNotificationService' in manifest and 'BIND_NOTIFICATION_LISTENER_SERVICE' in manifest
assert 'PetWidgetProvider' in manifest and 'TogetherWatchActivity' in manifest
assert 'DepartureService' in manifest and 'android.permission.FOREGROUND_SERVICE_LOCATION' in manifest
assert 'android.permission.ACCESS_BACKGROUND_LOCATION' not in manifest
assert all(any(item.get('name','').endswith(name) for item in results) for name in ['GifPlaybackTest','FrameCacheTest','FrameLoadPolicyTest','GifImageTest','FrameTimingTest','ActionScaleTest','ChatTimestampTest','PasteEditTest','CountdownNoticeTest','TimerCommandTest','OverlayWindowModeTest','WalkMotionTest','OutsideFrozenFrameTest','OutsidePolicyTest','OverlayCropTest','AlphaTouchMaskTest','DepartureRangeTest','DepartureFixPolicyTest','DepartureDeliveryPolicyTest','DepartureFlowTest','VolumeCommandTest','VolumeControlTest','CommonDeviceCommandTest','PhoneIntentTest','PhoneOfferStateTest','NotebookRecallTest','AppAliasTest','PhoneSettingsRequestTest','PhoneSettingsNavigationTest','NotebookQueryTest','PhoneCommandTest','MemoryReviewTest','DriveMarkdownTest','NoteFolderTest','TaskBookTest','CloudSessionTest','LifeMemoryTest','DeparturePolicyTest','LifeFlowTest','PlaceBookTest','WakeAudioPolicyTest','WakeGreetingFlowTest','WakeGreetingVoicesTest'])
assert 'PhotoPermissionActivity' in manifest and 'android.permission.READ_MEDIA_IMAGES' in manifest and 'android.permission.READ_MEDIA_VISUAL_USER_SELECTED' in manifest
assert all(any(item.get('name','').endswith(name) for item in results) for name in ['PhotoQueryTest','PhotoResultsTest','IdPhotoEvidenceTest'])
assert 'ScreenShareActivity' in manifest
assert 'ChatShortcutActivity' in manifest and 'android.intent.action.ASSIST' in manifest
assert 'WakeWordService' in manifest and 'android.permission.FOREGROUND_SERVICE_MICROPHONE' in manifest
assert 'SharedAskActivity' in manifest and 'android.intent.action.PROCESS_TEXT' in manifest and 'android.intent.action.SEND' in manifest
assert 'android.permission.READ_CALENDAR' in manifest and 'android.permission.WRITE_CALENDAR' not in manifest
accessibility_config=subprocess.check_output([str(build_tools/'aapt'),'dump','xmltree',str(apk),'res/xml/phone_accessibility.xml'],text=True)
assert re.search(r'canTakeScreenshot[^\n]*0xffffffff',accessibility_config), 'Screenshot capability missing from service metadata'
subprocess.run([sys.executable,str(root/'tools/package.py')],cwd=root,check=True)
output=artifacts/f'桌宠软件-v{short}-{label}.apk';shutil.copy2(apk,output)
source=artifacts/f'桌宠软件-v{short}-源码.zip';shutil.copy2(artifacts/'安魂曲-安卓桌宠样本.zip',source)
report={'version':version,'versionCode':code,'package':'com.requiem.pet','junit':counts,'lintWarnings':sum(item.get('severity')=='Warning' for item in lint),'apkSHA256':hashlib.sha256(output.read_bytes()).hexdigest(),'sameUpgradeCertificate':True,'certificateSHA256':certificate,'assetsMatchSource':True,'realDeviceTested':False,'realModelTested':False,'realGoogleLoginTested':False,'realWindowsCrossReadTested':False,'realAndroidCloudStorageTested':False,'mockCloudFlowTested':('drive-backup' in version),'realCameraTested':False,'cameraPolicyUnitTested':('outside' in version),'realWebSearchTested':False,'mockWebSearchTested':('web-search' in version)}
report.update({'mockAmbientSettingsTested':True,'realGameForegroundTested':False,'realBatteryBroadcastTested':False,'realMIUIReconnectTested':False,'mockNotebookUiTested':True,'noteProtocolUnitTested':True,'realNotebookDriveSyncTested':False,'realDesktopNotebookReadTested':False,'voiceScreenPolicyUnitTested':True,'realFloatingVoiceScreenshotTested':False,'sharedAskPolicyUnitTested':True,'mockSharedPublicPageTested':True,'realAndroidShareSheetTested':False,'realProcessTextTested':False,'realSharedImageDecodeTested':False,'quickScreenConsentPolicyUnitTested':True,'realQuickScreenButtonTested':False,'quickCaptureExpiryUnitTested':True,'realAccessibilityScreenshotTested':False,'realAutoStopProjectionTested':False,'watchCaptureModesPolicyUnitTested':True,'mockWatchCaptureModesUiTested':True,'realPeriodicAccessibilityCaptureTested':False,'realAndroid14WindowScreenshotTested':False,'mockScreenshotWatchFlowTested':True,'screenshotPixelsRegressionTested':True,'independentScreenshotIntervalTested':True,'localSayingsRotationTested':True,'sameNativeAndBrowserSayingsCatalogChecked':True,'aiFlavorCachePolicyUnitTested':True,'mockAiFlavorSwitchTested':True,'realAiFlavorGenerationTested':False,'wakePolicyAndGrammarUnitTested':True,'mockCustomWakeSettingsTested':True,'offlineLinuxKeywordModelTested':True,'realAndroidWakeMicrophoneTested':False,'realUserWakePhraseAccuracyTested':False,'realMIUIWakeLaunchTested':False})
report.update({'explicitScreenMemoPolicyTested':True,'mockVisualSummaryToCloudNoteTested':True,'boundedHistoricalVisualContextTested':True,'departureDriftAndCooldownUnitTested':True,'mockLifeSettingsTested':True,'realLocationPermissionTested':False,'realDepartureDetectionTested':False,'realClipScreenshotStorageTested':False,'multipleSavedPlacesPolicyTested':True,'legacySinglePlaceRoundTripTested':True,'mockSavedPlacesUiTested':True,'realLegacyAndroidPreferencesMigrationTested':False,'realMapViewerTested':False,'bluetoothWakeRoutePolicyTested':True,'narrowbandWakeResamplingTested':True,'mockWakeInputSelectionTested':True,'realBluetoothHeadsetWakeTested':False,'realBluetoothAsrHandoffTested':False,'wakeGreetingSequenceUnitTested':True,'mockWakeGreetingSettingTested':True,'realWakeGreetingTtsTested':False,'realWakeGreetingEchoTested':False,'wakeGreetingChineseVoiceSelectionUnitTested':True,'mockWakeGreetingPreviewAndDiagnosticsTested':True,'realWakeGreetingAudioFocusTested':False})
report.update({'mockTodoAndFolderUiTested':True,'realAndroidTodoNotificationTested':False,'realNativeGoogleFolderPickerTested':False,'selectedDriveFolderProtocolUnitTested':True,'markdownTreeImportUnitTested':True,'markdownImportConflictAndDeletionUnitTested':True,'realDriveMarkdownImportTested':False,'periodicMemoryEvidenceAndCursorUnitTested':True,'twelveHourMemoryNoNewContentSkipUnitTested':True,'mockMemoryReviewControlsTested':True,'realAndroidPeriodicMemoryTested':False,'realModelMemoryConsolidationTested':False,'mockMobileNotebookRowsAndBottomSyncTested':True,'longMarkdownLosslessSplitUnitTested':True,'markdownTrailingPartRetirementUnitTested':True})
report.update({'mockIndependentNoteEditorTested':True,'mockNoteNoAutoFocusTested':True,'realAndroidNoteBackGestureTested':False,'realAndroidFullNoteEditorTested':False})
report.update({'noteHashtagParserUnitTested':True,'mockBodyTagFilteringTested':True,'mockHierarchicalNoteFoldersTested':True,'greenPaletteContrastChecked':True,'realAndroidGreenThemeTested':False,'realDriveDerivedTagCrossReadTested':False})
report.update({'localNotebookQueryUnitTested':True,'naturalSystemCommandRoutingUnitTested':True,'realAndroidRingerModeTested':False,'realMIUISettingsIntentTested':False,'realLocalNotebookModelSummaryTested':False,'installedAppAliasUnitTested':True,'detailedSettingsRoutingUnitTested':True,'settingsFallbackPlanningUnitTested':True,'realMIUISettingsNavigationTested':False,'automaticNotebookRecallUnitTested':True,'notebookRecallCacheInvalidationUnitTested':True,'boundedRelevantNotebookExcerptsUnitTested':True,'realModelAutomaticNotebookRecallTested':False,'phoneIntentBoundaryUnitTested':True,'phoneSuggestionTokenExpiryAndConsumptionUnitTested':True,'mockPhoneSuggestionClickBridgeTested':True,'realPhoneSuggestionSettingsLaunchTested':False,'volumeIntentAndReadbackUnitTested':True,'rotationTargetUnitTested':True,'commonDeviceCommandRoutingUnitTested':True,'realDeviceMediaVolumeTested':False,'realTorchTested':False,'realRotationWriteTested':False,'departureSyntheticCoordinateFlowTested':True,'departureFreshnessAndBoundaryDeliveryUnitTested':True,'mockDepartureLocationCheckUiTested':True,'realAndroidLocationProbeTested':False,'realMIUIBackgroundDepartureTested':False,'departure100MeterDefaultAndMigrationUnitTested':True,'mockDeparture100MeterUiTested':True,'overlayPhysicalWindowCropGeometryUnitTested':True,'alphaVisibilityAndTouchSeparationUnitTested':True,'realMIUILauncherTapThroughTested':False,'realNativeCroppedOverlayGestureTested':False})
report.update({'outsideFrozenFrameGenerationUnitTested':True,'pausedCameraManualSendPolicyUnitTested':True,'elapsedTimeWalkMotionUnitTested':True,'realPausedCameraQuestionTested':False,'realDeviceWalkingSmoothnessTested':False})
report.update({'floatingPasteEditUnitTested':True,'realAndroidClipboardPasteTested':False,'realMIUIFloatingTextActionModeTested':False})
report.update({'gifReferencePixelDecodeUnitTested':True,'gifVariableFrameTimingUnitTested':True,'perActionScaleUnitTested':True,'mockGifImportAndScaleUiTested':True,'realAndroidGifImportTested':False,'realAndroidGifPlaybackTested':False})
report.update({'preparedFrameCacheOwnershipUnitTested':True,'largeSheetSinglePassPolicyUnitTested':True,'mockAsyncThumbnailAndDraftRetentionTested':True,'realLargeActionLoadLatencyTested':False,'realBitmapCacheLifecycleTested':False})
report.update({'gifOriginalAndUniformPlaybackPolicyUnitTested':True,'wholeGifBeforePlaybackUnitTested':True,'mockLocalGifTimingReportAndSettingTested':True,'realUserGifFixedFramePauseTested':False})
report.update({'asyncThumbnailSampleSvgHiddenBrowserTested':True,'asyncThumbnailSingleImageAndDraftPreservationTested':True,'realAndroidDuplicatePetFigureTested':False})
report.update({'displayedMaterialScaleAndPackPolicyUnitTested':True,'mockPendingAndFallbackScaleIsolationTested':True,'mockSourceFpsAndGifTimelineIsolationTested':True,'mockManualFpsSelectsUniformAndPreservesOtherActionsTested':True,'realDeviceActionMaterialIsolationTested':False})
report.update({'photoCommandBoundaryUnitTested':True,'bundledPhotoLabelModelChecked':True,'realAndroidPhotoPermissionTested':False,'realPhotoRecognitionAccuracyTested':False,'realSystemGalleryLaunchTested':False,'photoResultsAppendAndHistoryUnitTested':True,'photoDragClampingUnitTested':True,'idPhotoTextEvidenceUnitTested':True,'realPhotoResultWindowGesturesTested':False,'realPortraitDetectionTested':False,'realIdPhotoOcrTested':False})
(artifacts/f'v{short}-verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
(artifacts/f'SHA256SUMS-v{short}.txt').write_text(''.join(hashlib.sha256(path.read_bytes()).hexdigest()+'  '+path.name+'\n' for path in [output,source]))
print(json.dumps({'tests':counts,'apk':str(output),'sha256':report['apkSHA256']},ensure_ascii=False))
