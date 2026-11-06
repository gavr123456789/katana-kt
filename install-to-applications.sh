#!/bin/bash

# build the app bundle
./gradlew :composeApp:createDistributable || exit 1

# find the built app folder
src=$(find composeApp/build/compose/binaries -name '*.app' -type d | head -1)
if [ -z "$src" ]; then
  echo "app bundle not found"
  exit 1
fi

name=$(basename "$src")
dest="/Applications/$name"

# remove the old version and install the new one
rm -rf "$dest"
cp -R "$src" "$dest"

echo "installed to $dest"
