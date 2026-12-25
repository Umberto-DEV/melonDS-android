"""Check an existing raw am instrument -w -r transcript, without using ADB."""
import argparse
from pathlib import Path
import re


CONDITIONAL = {
    "large": "me.magnum.melonds.common.cheats.LargeImportAndroidTest#normalHeapStreamsLargeCatalogAndRollsBackInterruptedReplacement",
    "work": "me.magnum.melonds.common.workers.CheatImportWorkManagerTest#cancelUniqueImportRemovesNotificationAndAllowsNextKeepImport",
    "rows": "me.magnum.melonds.ui.LibraryRowCaptureTest#captureRowsAndDetails",
    "capture": "me.magnum.melonds.ui.cheats.CheatUiCaptureTest#captureSyntheticSearchAndModifier",
    "frontend": "me.magnum.melonds.ui.emulator.FrontendLaunchTest#coldAndWarmFrontendIntentsPreserveDocumentIdentity",
    "gles": "me.magnum.melonds.ui.emulator.RealGlesFallbackTest#realShaderFailureKeepsSoftwareFramesAndRequestedPreferences",
    "prompt": "me.magnum.melonds.ui.settings.NotificationPromptAndroidTest#onlyBackgroundRequestsAccessAndDenialLeavesTheImportEnqueued",
}


def check(text, expected_passes=61, case=None):
    text = text.replace("\r\n", "\n")
    fields, results = {}, {}
    active = None
    for line in text.splitlines():
        field = re.fullmatch(r"INSTRUMENTATION_STATUS: (class|test)=(.+)", line)
        if field:
            key, value = field.groups()
            if key in fields:
                raise ValueError("Repeated instrumentation field")
            fields[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE:"):
            if set(fields) != {"class", "test"}:
                raise ValueError("Incomplete test identity")
            name = fields["class"] + "#" + fields["test"]
            fields.clear()
            code = int(line.split(":", 1)[1])
            if code == 1 and active is None and name not in results:
                active = name
            elif code in (0, -4) and name == active:
                results[name] = code
                active = None
            else:
                raise ValueError("Failed, ignored, repeated or unpaired test")
    total = re.findall(r"^OK \((\d+) tests?\)$", text, re.M)
    if (fields or active or total != [str(len(results))] or
            re.findall(r"^INSTRUMENTATION_CODE: (.*)$", text, re.M) != ["-1"] or
            not text.rstrip().endswith("INSTRUMENTATION_CODE: -1")):
        raise ValueError("Invalid or incomplete runner summary")
    skipped = {name for name, code in results.items() if code == -4}
    passed = len(results) - len(skipped)
    if case:
        if results != {CONDITIONAL[case]: 0}:
            raise ValueError("Selected case did not pass exactly once")
    elif passed != expected_passes or skipped != set(CONDITIONAL.values()):
        raise ValueError("Unexpected pass count or conditional test set")
    return passed, len(skipped)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    options = parser.add_mutually_exclusive_group()
    options.add_argument("--expected-passes", type=int, default=61)
    options.add_argument("--case", choices=sorted(CONDITIONAL))
    args = parser.parse_args()
    try:
        counts = check(args.log.read_text(), args.expected_passes, args.case)
    except (OSError, ValueError):
        parser.error("Instrumentation result rejected. Check identities, statuses and summary.")
    print(f"{args.case or 'default'} passed={counts[0]} conditional={counts[1]}")
