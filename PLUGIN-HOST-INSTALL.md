# Newton — Keyflow built-in physics workspace

Newton is integrated into the existing Keyflow app as one native plugin entry. Do not install a separate Newton Lite/Planck.js web plugin. The build removes the previous bundled Newton Lite entry once while leaving unrelated user-installed tools untouched.

Use the built-in **Newton** card in Plugins to open the workspace. On phones, the workspace is separated into VIEW, BODIES, BODY PROPS, JOINTS, WORLD and EXPORT. The preview shows Keyflow project layers in composition space; BODIES controls which layers participate in the simulation; BODY PROPS edits the selected collider and body; JOINTS and WORLD control scene behavior; EXPORT writes editable keyframes back to the selected original layers.

The physics backend is independent of Motion Boutique's proprietary Newton source. Eligible basic rigid-body scenes run through Box2D/Poly2Tri natively. Advanced features and settings that Box2D cannot represent are routed to the compatibility solver, and the active solver is shown in the UI.

The build does not claim full parity or exact rendering for every Keyflow source class. Text font/style recovery, unusual paths, custom shape sources, transform edge cases, long previews and Android 12 runtime behavior must still be checked on device.