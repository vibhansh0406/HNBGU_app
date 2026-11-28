# Security history purge

Run these steps ONLY after rotating the Google OAuth web client secret.

## Prerequisites
- Install git-filter-repo: `pip install git-filter-repo`
- Clone a fresh mirror: `git clone --mirror https://github.com/Vibhansh0406/hnbgu_app.git`

## Purge leaked files from all history
```
cd hnbgu_app.git
git filter-repo --invert-paths --path build-output/campusone-debug.apk --path CampusOne/app/google-services.json --path .andcode-attachments/google-services.json
```

## Force-push
```
git push origin --force --all
git push origin --force --tags
```

## Collaborators
All collaborators must delete their local clones and re-clone. Do not pull/merge into old clones.

## Verify
```
git log --all --full-history -- build-output/campusone-debug.apk
```
should return nothing.
