#! /bin/sh
url_screen_01='https://github.com/zoff99/aod/releases/download/nightly/aod_nightly_settings.png'
url_screen_02='https://github.com/zoff99/aod/releases/download/nightly/aod_nightly_picker.png'

_HOME2_=$(dirname $0)
export _HOME2_
_HOME_=$(cd $_HOME2_;pwd)
export _HOME_

basedir="$_HOME_""/../"

cd "$basedir"
wget "$url_screen_01" -O ./fastlane/metadata/android/en-US/images/phoneScreenshots/101.png
wget "$url_screen_02" -O ./fastlane/metadata/android/en-US/images/phoneScreenshots/201.png
