#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=.work/unit
mkdir -p "$dest"
javac --release 11 -Xlint:all -Werror -d "$dest" shared/src/main/java/dev/cadence/core/*.java tests/java/dev/cadence/core/*.java companion/src/engine/java/dev/cadence/copy/{Words,PlayerApp,TileComposer}.java \
    companion/src/main/java/dev/cadence/companion/{LayerTiming,PatchSource,PlaybackReport,PrimeLayout,RateText,ReleaseInfo,SurfaceDump,Targets}.java \
    extensions/extension/src/main/java/dev/cadence/tv/{DisplayWait,PrimeAction,PrimeGrid,PrimeLabel,PrimeMenu,PrimeNavigation,PrimeFocus,PrimeReflow,PrimeResume,PrimeStart}.java tests/java/dev/cadence/tv/*.java \
    companion/src/profiles/java/dev/cadence/companion/ProfileRules.java tests/java/dev/cadence/companion/*.java
java -cp "$dest" dev.cadence.core.CoreTests
java -cp "$dest" dev.cadence.companion.ProfileTests
java -cp "$dest" dev.cadence.companion.TimingTests
java -cp "$dest" dev.cadence.companion.PlaybackReportTests
java -cp "$dest" dev.cadence.companion.SurfaceDumpTests
java -cp "$dest" dev.cadence.companion.ReleaseTests
java -cp "$dest" dev.cadence.companion.PatchSourceTests
java -cp "$dest" dev.cadence.companion.TileTests
java -cp "$dest" dev.cadence.companion.PrimeLayoutTests
java -Xmx128m -cp "$dest" dev.cadence.companion.DisplayTimingTests
java -cp "$dest" dev.cadence.tv.PrimeGridTests
java -cp "$dest" dev.cadence.tv.PrimeMenuTests
java -cp "$dest" dev.cadence.tv.PrimeStartTests
java -Djava.awt.headless=true -cp "$dest" dev.cadence.tv.PrimeResumeTests
