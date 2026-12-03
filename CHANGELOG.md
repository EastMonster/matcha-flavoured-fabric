### Synced with Matcha Flavoured 1.12.10
- Check the upstream [changelog](https://modrinth.com/datapack/matcha-flavoured/version/1.12.10+dp)!

### New Features

It’s been a while… and this version brings a lot of new features!

- [Enderscape](https://modrinth.com/mod/enderscape) compatibility! ([#19](https://github.com/EastMonster/matcha-flavoured-fabric/issues/19))
  - Matcha makes very few changes to the End, so I think this is a great fit.
  - New advancements are added to Matcha’s End advancement tab.
  - Extra Blaze Rod drops are automatically enabled when Enderscape is installed.
- Improved compatibility with [Presence Footsteps](https://modrinth.com/mod/presence-footsteps).
  - Walking on dirt slabs no longer sounds so *hard*.
- Added an [AppleSkin](https://modrinth.com/mod/appleskin)-like preview for health restored by food.
  - Enabled by default; can be disabled in the settings.
- Updated Clifftree support to version 4.0.3.
- The Angler’s Almanac can now be opened by right-clicking!
  - Maybe it’s not very practical, but I think it’s COOL.
- Added a dedicated Matcha settings button.
- Added Matcha-styled textures for JEI.
  - Requires JEI 31.17.0 or later.

### Tweaks

- Removed two invalid entries from the Angler’s Almanac.
- Slightly reduced the JAR file size.

### Bug Fixes

- Fixed the rarity of two blessings not matching upstream.
- Fixed Bedrock Busters, Warding Stones, and Asylum Seekers being unstackable.
- Fixed dead mobs that had not yet disappeared potentially being selected as Warding damage targets.
- Fixed other players being able to continue trading in an open window after Amnestic was used on the villager.
- Fixed nearby players hearing fishing catch notification sounds.
- Fixed several timing issues.
- Synced several loot table differences with upstream.

### Note

- The internal data migration schema version is now v10.
  - The Angler’s Almanac is now a separately registered item (`matcha:anglers_almanac`).