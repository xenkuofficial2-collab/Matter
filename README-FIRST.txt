KEYFLOW — NEWTON PROJECT

IMPORTANT: Read PROJECT-HANDOFF.md first. It is the canonical and current project specification.

THE ACTUAL GOAL
Integrate Newton into the existing Keyflow app with its complete features, settings, controls, physics behavior, preview and export workflow. Do not create a separate app, toy demo, Newton Lite, Newton 4, MatterAE or Matter Motion replacement.

ENGINE RULE: DO NOT USE BOX2D. Do not substitute Box2D, Planck.js, Matter.js or another off-the-shelf physics engine. Implement the required engine behavior independently as a first-party engine. Do not claim to have Newton's proprietary source.

PUPPET RULE
Keyflow ALREADY has a Puppet Tool. Do not build another one. Fix the existing parenting/deformation bug so linked child layers (such as eyes/mouth) follow the parent's actual animated Puppet mesh deformation, preserving local offsets and their own animation. Ordinary transform inheritance alone is not enough.

PROJECT REQUIREMENTS
- Modify the existing Keyflow app.
- Deliver incremental ZIP patches containing only changed/new files.
- Include progress, remaining work, exact installation/GitHub upload steps, and verified vs. unverified tests.
- Never claim a build, device test, feature or full Newton parity without evidence.

RECOVERY MATERIAL
This repository contains recovered APK contents and reverse-engineering material. It is not a perfect reconstruction of the original source project. Historical files under recovery/ are archival evidence, not current feature requirements.

REPOSITORY
https://github.com/xenkuofficial2-collab/Matter

WINDOWS UPLOADER
upload-to-github.bat is retained for the repository's existing upload workflow. Run it from the extracted kit directory after checking its prompts and target branch.