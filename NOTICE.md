# Notice

## Built-in Model Licenses

Built-in model assets are not covered by the Apache License 2.0.

`metadata.license` in `assets/ysm/builtin/**/ysm.json` is the authoritative license statement for each built-in model asset, and `metadata.authors` retains its author and attribution information.

## Third-Party Licenses and Source Attribution

This repository contains third-party works included via source copying, modification, or build-time shading. Third-party works retain their original licenses and copyright notices and are not relicensed under Apache License 2.0 by virtue of being in this repository.

### Directly Copied or Modified Java Source Code

| Scope in Repository | Upstream Project | License | Snapshot Notes | Bundled License |
|---|---|---|---|---|
| `com/elfmcys/ysm/lib/concentus` | [Concentus](https://github.com/lostromb/concentus) | BSD-style Opus/Concentus terms | Exact revision cannot be proven from current source | `licenses/concentus` |
| `com/elfmcys/ysm/lib/gagravarr` | [VorbisJava / Gagravarr](https://github.com/Gagravarr/VorbisJava) | Apache-2.0 | Exact revision cannot be proven from current source | `licenses/vorbis-java-core` |
| `com/elfmcys/ysm/geckolib3` | [GeckoLib](https://github.com/bernie-g/geckolib) | MIT | Contains modifications by this project; exact revision cannot be proven from current source | `licenses/geckolib` |
| `com/elfmcys/ysm/mclib` | [McLib](https://github.com/mchorse/mclib) | MIT | Exact revision cannot be proven from current source | `licenses/mclib` |
| `com/elfmcys/ysm/molang` | [Mocha](https://github.com/unnamed/mocha) | MIT | Contains modifications by this project; exact revision cannot be proven from current source | `licenses/molang` |

### Bundled Dependencies

The build relocates and shades a customized [QuickBuffers](https://github.com/HebiRobotics/QuickBuffers) runtime into the final artifact. The pairing record in `libs/` identifies the fork version of the distributed runtime and the original Java source tree. The source retains its original copyright notices, and the bundled Apache-2.0 text is located in `licenses/quickbuffers`.

`licenses/` also contains license texts for native and other third-party components distributed with the Java artifact.

The legacy native importer embeds a modified CityHash 64-bit implementation and a ChaCha/HChaCha reference implementation required for format compatibility. Their origins and licenses are documented in `licenses/cityhash` and `licenses/legacy-chacha` respectively; these notices must be distributed alongside the main native libraries for all three platforms.

The list of third-party components, versions, and licenses for the Native project is maintained in its own repository: [THIRD_PARTY_LICENSES.md](https://github.com/YesSteveModel/YesSteveModel-Native/blob/dev/THIRD_PARTY_LICENSES.md).

This list is compliance assistance material and does not replace the full text of the respective upstream licenses.
