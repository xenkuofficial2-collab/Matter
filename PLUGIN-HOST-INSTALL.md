# Newton — Keyflow built-in physics workspace

Newton is integrated into the existing Keyflow app as one native plugin entry. Do not install a separate Newton Lite/Planck.js web plugin. The build removes the previous bundled Newton Lite entry once while leaving unrelated user-installed tools untouched.

Use the built-in **Newton** card in Plugins to open the workspace. On phones, the workspace is separated into VIEW, BODIES, BODY PROPS, JOINTS, WORLD and EXPORT. The preview shows Keyflow project layers in composition space; BODIES controls which layers participate in the simulation; BODY PROPS edits the selected collider and body; JOINTS and WORLD control scene behavior; EXPORT writes editable keyframes back to the selected original layers.

The physics backend is independent of Motion Boutique's proprietary Newton source. Eligible basic rigid-body scenes run through Box2D/Poly2Tri natively. Advanced features and settings that Box2D cannot represent are routed to the compatibility solver, and the active solver is shown in the UI.

The build does not claim full parity or exact rendering for every Keyflow source class. Text font/style recovery, unusual paths, custom shape sources, transform edge cases, long previews and Android 12 runtime behavior must still be checked on device.

## Puppet parent and Group support

The native Puppet integration keeps Keyflow's original Puppet inspector and compositor. Layers with a valid native parent ID follow the parent's evaluated Puppet triangle mesh during rendering; the bridge copies the render-transform map and does not rewrite saved transform keyframes. Parent chains are processed with cycle guards, and the native X/Y anchor fields are read in the correct axis order.

Eligible Group layers (`CWUidU`) use Keyflow's own Group compositor to produce the combined image. The integration generates and validates a native-format deformation grid for that composite, initializes Keyflow's default Puppet state for a new Group only after the mesh is valid, and refreshes bridge-generated meshes when the composite bounds change. Existing PuppetPin rest and current/deformed positions are remapped when a generated mesh is resized. Imported/user-authored Puppet meshes are not overwritten.

The Group mesh is a uniform grid over the composite bounds rather than an alpha-contour triangulation. CI verifies source compilation, regression tests, APK rebuild, alignment and signing; it cannot verify every editor interaction. Pin placement, complex/nested Groups, animated child bounds, mask/opacity/visibility/stacking combinations, deformation quality and project save/reopen still need an actual Android-device check.
