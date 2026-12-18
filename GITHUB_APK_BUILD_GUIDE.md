# Build AI Video Studio APK with GitHub Actions

## Important: repository root layout
Upload the **contents of this folder** to the root of your GitHub repository. Do not upload the enclosing `AI_Video_Studio_GitHub_Ready` folder as one nested folder.

After upload, the repository root must show these items directly:

- `.github/workflows/build-apk.yml`
- `app/`
- `backend/`
- `build.gradle.kts`
- `settings.gradle.kts`
- `gradle.properties`

The workflow file must be at exactly `.github/workflows/build-apk.yml` from the repository root. GitHub will not discover it if it is nested under another project folder.

## Run the build
1. Open the repository on GitHub.
2. Open the **Actions** tab and enable Actions if GitHub asks.
3. Select **Build Android APK** on the left.
4. Press **Run workflow** and select the `main` branch.
5. Wait for the run to finish. If it fails, open the failed run and expand the first red step.
6. When successful, scroll to **Artifacts** and download `AI-Video-Studio-debug-apk`.
7. Extract the downloaded artifact ZIP; it contains `app-debug.apk`.

## If Actions does not show the workflow
Check that `.github/workflows/build-apk.yml` exists at the repository root, the default branch is `main` or `master`, and GitHub Actions is enabled.

## App capability note
This build creates the current Android Studio starter app. It is not yet a complete mobile client for every AI-rendering backend feature described in the backend notes. A successful APK build does not mean the AI video generation pipeline is connected end-to-end.
