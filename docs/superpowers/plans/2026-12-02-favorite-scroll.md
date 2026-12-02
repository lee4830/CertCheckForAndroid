# Favorite scroll and insertion order

User authorized implementation, push, build and release. Existing delegated details apply.

- [x] Reproduce editing/background refresh moving the list to top with device regression test.
- [x] Reuse current favorites ScrollView and window; rebuild only list content and restore the
first surviving visible endpoint's offset before drawing. Coalesce updates arriving before layout.
- [x] Prepend newly added favorites; migrate old ascending insertion order once without changing
metadata. Editing never changes order; removing and adding again makes an item newest.
- [x] Verify nickname dialog, repeated background metadata updates, deletion/insertion and order
persistence; run full unit/device suites and lint.
- [ ] Sign v1.1.1 (versionCode 4), verify upgrade, push and publish APK/checksum.
