# OLPG TV automation

Use a dedicated public GitHub fork of Sarg338/Homestead with main as its default branch.
The built-in updater reads public releases without credentials. Only publish the contents
of this repository after reviewing the sports defaults for personal information.
Keep parent-folder device backups, TV screenshots and credentials outside the repository.

## Activation

1. Push the customization, tests and workflow together to the fork. Enable Actions
   on the fork. Run OLPG TV in check mode and inspect the build log.
2. Set the repository Actions variable OLPG_AUTO_SYNC to true to check for the
   latest stable upstream release daily at 09:23 UTC. Manual sync works independently.
   Sync writes directly to main after successful tests and an APK build. Branch
   rules requiring a pull request will block that push. Keep auto sync off if
   you want review before merging. Enable workflow failure notifications in GitHub.
3. Create a release environment limited to main. Use a dedicated, backed-up Android
   signing keystore with alias olpg and one password for the store and key.
   Store its single-line Base64 encoding as OLPG_KEYSTORE_BASE64 and the password as
   OLPG_KEYPASS in environment secrets. Never commit either. Keep a separate
   secure backup. Future upgrades require the same signing identity.
4. Set repository Actions variable OLPG_RELEASES to true only when publication
   is approved. Run release manually to publish current main. Successful syncs
   with new changes then also publish. An environment reviewer can gate publication.
   To pause publishing, remove the variable. To pause merges, remove OLPG_AUTO_SYNC.

## Behavior and recovery

Pull requests and pushes to main only run checks. A disposable test key is used.
The release job signs the aligned APK separately and publishes it with SHA256SUMS.
CI builds rewrite the updater destination to the running repository and set
versionName to 3.0.RUN_NUMBER and versionCode to 10000 + RUN_NUMBER in the build
workspace only. Preserve the workflow counter or raise the version baseline before
moving repositories. Local builds retain upstream metadata.

A merge conflict, change to guarded workflow/build/test files, failed test or failed
build stops promotion. Review the Actions log and resolve upstream changes manually.
If signing or publication fails after promotion, correct the settings and run release
on main. A sync with no new upstream commits skips the build and release.

The app still uses com.homestead.launcher. A different signing key prevents
an in-place upgrade from upstream Homestead. Plan migration and preference backup
before installing. No workflow deploys to a TV.
