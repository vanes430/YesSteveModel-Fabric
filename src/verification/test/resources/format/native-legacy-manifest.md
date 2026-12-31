# Native legacy Manifest vector

This vector comes from `ProjectsCompleteDeterministicPayloadAndPreservesBusinessAnomalies` in `ysm-ng/modules/test/src/legacy_historical_decoder_test.cc`. On 2026-11-06 on Windows x64 Release, real `conversion::Convert` was invoked and `result.payloads[0].bytes` was exported verbatim. The export probe is not part of production or test entry points.

- SHA-256: `ddabc5c0366d088820def2ba04584c32f8360e8125a11b0c3c185ba09b55e288`.
- Expected ModelId: `hash:000102030405060708090a0b0c0d0e0f00000000000000000000000000000000`.
- Java's `LegacyIdentityInteropTest` reads these raw native bytes and verifies the canonical mapping, Manifest, and property 2. This file contains only the Manifest; it does not prove that the full asset reference closure is loadable.

The format is not frozen. Explicitly review the identity contract before modifying this vector; running tests must not reconstruct expected bytes via the Java serializer.
