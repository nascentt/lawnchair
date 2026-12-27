# Local patches

The numeric notification badge uses a small change in the SystemUI submodule. The submodule is upstream-owned, and the local fork `nascentt/platform_frameworks_libs_systemui` does not exist, so the patch is kept in this repository instead of committing an inaccessible submodule gitlink.

After cloning this repository, initialize the pinned submodule and apply the patch before building:

```bash
git submodule update --init platform_frameworks_libs_systemui
bash scripts/apply-systemui-patches.sh
```

The script only applies to the pinned SystemUI revision used by this Nightly snapshot, is safe to rerun, and refuses a different submodule base or conflicting local edits. When the Nightly base is updated, review/rebase the patch and update the expected commit deliberately.
