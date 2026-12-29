# Retexture Studio (1.21.11, Fabric)

NOT YET COMPILED OR TESTED. If the build fails, paste the error back.

## Build (needs JDK 21 and internet)
Windows: `gradlew.bat build`   macOS/Linux: `./gradlew build`
The mod is build/libs/*.jar (not the -sources one).

## Install
Install Fabric Loader for 1.21.11, then put the jar and Fabric API into .minecraft/mods.

## Use
Press R, pick a pack and texture, type the item and name, Save. Export is under Rules.
Exported zip: config/retexture_studio/export. Put it in resourcepacks.

## v1 limits
Textures and item models (textures a model borrows from other packs are not copied).
Name colors are client-only and not part of the export. Vanilla export matches names exactly and
case-sensitively. Keep retexture_studio_runtime.zip at the top of the pack list.
