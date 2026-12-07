KEYFLOW — NEWTON CLEAN RESTART

Read PROJECT-HANDOFF.md first.

Work order:
1. Fix existing Keyflow Puppet physics parent-child linking.
2. Verify it in the APK and on an Android device.
3. Inspect the Newton source files the user supplies.
4. Implement real Newton and its full feature set.
5. Add Newton through a proper Plugins section in Keyflow's existing editor toolbar.

Keyflow already has a Puppet Tool. Do not create another Puppet editor. Linked children (eyes, mouth, accessories) must inherit the parent's evaluated Puppet mesh deformation.

Box2D is allowed if Newton requires it. Do not decide either way before inspecting supplied Newton files.

The old experimental Newton/Matter Motion engine, Newton Lite, generic plugin installer, floating More/Plugins UI and placeholder Newton screen are removed. Do not restore them.

Current source fix converts child positions into parent mesh-local coordinates and converts mesh deformation back into composition space. Java regression suites passed in GitHub Actions; complete APK and device verification are still pending.

For every update: provide a small incremental ZIP, progress, remaining work, exact GitHub/install steps, and verified vs. unverified tests.

Repository: https://github.com/xenkuofficial2-collab/Matter
Branch: work/newton-clean-restart
