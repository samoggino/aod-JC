#!/usr/bin/env bash
#
# Puts the Android runtime of the Robolectric tests into the local Maven
# repository before the tests start. Robolectric downloads it by itself, but
# tries only once, and Maven Central often answers "429 Too Many Requests" to
# CI machines: every Robolectric test then fails. Here the download is
# retried, first from Maven Central, then from Google's mirror of it, and the
# checksum is verified. A file already there (CI cache) is kept.
#
# The version belongs to robolectric 4.14.1 and @Config(sdk = 34). After a
# change of either, Robolectric simply downloads the new one itself.

set -u

V=14-robolectric-10818077-i7
F="android-all-instrumented-$V.jar"
SHA512=7cdc0b1306e7865f1acd25a363073149654caee5b8e278c5ae37ff4724185724eff39f0b0111800b521e640bb28698d9d2e655134a801569a0f07470e7b5f455
DIR="$HOME/.m2/repository/org/robolectric/android-all-instrumented/$V"

good() { echo "$SHA512  $1" | sha512sum -c --status; }

if [ -f "$DIR/$F" ] && good "$DIR/$F"
then
    echo "$F already there"
    exit 0
fi

mkdir -p "$DIR"
for wait in 0 5 15 30
do
    sleep "$wait"
    for base in https://repo1.maven.org/maven2 \
                https://maven-central.storage-download.googleapis.com/maven2
    do
        if curl -fsSL -o "$DIR/$F.part" \
                "$base/org/robolectric/android-all-instrumented/$V/$F" \
            && good "$DIR/$F.part"
        then
            mv "$DIR/$F.part" "$DIR/$F"
            echo "$F from $base"
            exit 0
        fi
        rm -f "$DIR/$F.part"
    done
done
echo "could not download $F" >&2
exit 1
