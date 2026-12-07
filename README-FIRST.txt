KEYFLOW — NEWTON CLEAN RESTART

Read PROJECT-HANDOFF.md first.

The old experimental Newton/Matter Motion workspace, engine, Lite sidecar, web-plugin installer and floating More menu entry are being removed. Do not restore those components.

The user will provide Newton source files. Inspect those exact files before implementing the new engine or UI. Newton must be integrated into Keyflow with its actual features and settings. Box2D is allowed if Newton requires it; do not assume either way before inspecting the supplied files.

Keyflow already has a Puppet Tool. Do not build another one. The existing parent/child Puppet deformation bug remains a separate task.

The current branch contains only a clean Plugins entry shell and Newton placeholder, not a finished Newton implementation. CI success does not prove correct toolbar placement or device behavior.

For every update: provide a small incremental ZIP, progress, remaining work, exact GitHub/install steps, and verified vs. unverified tests.

Repository: https://github.com/xenkuofficial2-collab/Matter
Branch: work/newton-clean-restart
