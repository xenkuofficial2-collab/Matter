# JADX 1.5.7 error triage

Source: successful analysis artifact from [workflow run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557). JADX's log ends with `finished with errors, count: 387` and exit code 3.

## Output scan

A scan of generated Java sources found:
- 181 Java files with at least one inline `JADX ERROR` marker.
- 174 are in the obfuscated `p000` namespace.
- 7 are third-party/framework classes.
- No inline error marker was found in the 62 named `com.ryn.keyflaw` Java files.
- There are 233 inline error markers across those files. This differs from JADX's 387 total error count because a file can contain multiple failed methods and not every error necessarily becomes an inline source comment.

This is a triage signal, not proof the 62 named classes are semantically perfect. Much of the actual app logic is obfuscated in `p000`.

## Inline error categories

| Error category | Markers |
|---|---:|
| RegionMakerVisitor overflow | 82 |
| IfRegionVisitor runtime failures | 55 |
| Type inference failed | 29 |
| Types fix failed | 26 |
| RegionMakerVisitor runtime failures | 9 |
| ModVisitor runtime failures | 6 |
| ConstructorVisitor null-pointer failures | 6 |
| RegionMakerVisitor stack overflow | 5 |
| BlockProcessor runtime failures | 4 |
| Method generation errors | 3 |
| BlockProcessor null-pointer failures | 3 |
| SwitchBreakVisitor unsupported operations | 2 |
| Other isolated visitor failures | 3 |

The dominant failures are control-flow reconstruction and SSA/type inference. Use Apktool smali as the reference for those methods instead of trusting generated Java control flow.

## High-priority app classes

- `XYmDdY`: depth-model worker. Its Java output has an IfRegionVisitor error. The matching smali was inspected and confirms the REALTIME path tries GPU first, then CPU on failure.
- `sDnRi`: depth worker/coordinator; its Java output contains multiple type-inference errors. Use smali as primary evidence.
- `yXoOOCK`: app startup/shared context and GPU/device information code; affected by an inline error.
- `e1vGHOY`: referenced from `MainActivity.onCreate`; inspect exact startup role against smali.
- `ApILm2ygx`, `wa1`, `rKVRNJNi`, `yJVYMlLi`, `znsBOEPGL`: obfuscated classes imported by app-owned entry/base classes; map their responsibilities before modifying them.

These are priorities, not a claim that every class has the same severity. Smali files are under `analysis-output/apktool/smali/` through `smali_classes4/` in the Actions artifact.

## Third-party files with inline errors

- `com/google/protobuf/YfXry.java`
- `org/mozilla/javascript/Interpreter.java`
- `org/mozilla/javascript/NativeString.java`
- `org/mozilla/javascript/TokenStream.java`
- `org/mozilla/javascript/dtoa/DoubleFormatter.java`
- `org/mozilla/javascript/optimizer/BodyCodegen.java`
- `org/mozilla/javascript/regexp/NativeRegExp.java`

These are not app-owned classes; protobuf and Mozilla Rhino are packaged libraries.

## Full affected obfuscated class list

```text
AbstractC0601jt, AbstractC0672lq, AbstractC0743nn, AbstractC1122w8, Ageyy7KY, ApILm2ygx, ApP8u0hhl, AsQC8, AwlLy9, B3DMNQp, BH7q621j, CtCUGg, DJQpfsnE, DfZPH1JYF, Dl0BRjF, E4GoMKj, EbJDTmBCq, FbndO, FiYDyQK, Fp5lC, GH54Yq, GN7Dj, GoV0FL, GslZI9, HCvE4WJGa, HetWOxIC, ICDJmu, ICsRQeI, IFSRB, IXiVMm, IvG5zEKow, J9vb3w, Jzf3mD, KNfgl, KecH9P, KvYJPt, LVO9i57, LqTpGnmz, M5Li0tM, NCMNAfI, NHK7R3, NSZeWFBV, NolRvVC, NyKyDxZ, Oiaab, OtiJy, QFfuHFA, QMSJeaWI, QSn8Elr, QXNZ1NI, QZP81, Rqp4gM, SdvWTxn, SzC40NrxB, U2MW6, U2n9wGqo, UuxmVJjT, V4t5yot, VDnubydKG, Vg0sw, Vpi6UGzum, WHNQv, XHRek66r0, XO91tjc, XYmDdY, Xh6ybWDng, XsyG4d, Z1kPWR, Z5VT80M0b, ab8PUno, al5G34g, avHLb9S, cUUiVm66, ckHPgOa, cnHF8gcl, cszXe, ctwSoz3, cwqWhIYRA, dGLPSj, dVCq4R, dl1, e1vGHOY, eH1w27, eW1VAXNZK, f7LzsmzE, fE2nxiy, fnGZB, g4a4EQyq, g81, gWCJ7m, gfOBoa8d1, hIpUN, hJ7KK6R, hcOana, hgc7Lhsmd, hk0, huOxe6, i3kWb, i9VI17, iWx3C, j09xrd4Ja, j8XNULfcD, jNhpgEx, jVVaiG0a8, jkH2mZbF, jwaorkxtj, kDt5gY, kQYsYW, klpKJ, knlakI, lEAh1t5, lGg5EMk, lI4bLyw, m5UE4w, mGwhAii, mUhWFDlF, mlzNn, mm0, nHkLzac, nYCVSJ, oQmJXxM7O, oRT7k0ik, oWUQ5Sa, ousRA, pJQeg, pL1ZyU7s, pPbSr, pX9h4T, puf7DI, pzfmwoqvD, q4CGx, qmuDwd, rKVRNJNi, rWL1s0, rzH9z2, sDnRi, sOIsVGRo, sgehyOMH, spKoka, t01, t8ti8E, tM6BbS, tOQkKvtdl, tbRal3m, tgrVakN, tujvLESCk, uHQuORIu, uT6SVdSu, ub1, ulfAJdJ, uoW6oa1WZ, urFKOgy, urZI7sID4, usLdbIwZ, usaMvqbl, vk1, wB4XP, wSqJLF, wa1, wp0, xRymfGj, xpwkma06, y2ZsNFm, yJVYMlLi, yKM1K, yNSixzM, yXoOOCK, yi7HU, ynnXcsu, yvusu, yyfiL9E7, zLNI6y, znsBOEPGL, zp1
```

## Recommended recovery method

1. Treat Apktool smali as the reference for each affected method.
2. Use JADX Java only for readable types, names, and surrounding context where structurally sound.
3. Compare exact class/method descriptors in smali with Java, then manually reconstruct small, testable equivalents.
4. Preserve original behavior and checks; do not patch DEX or remove security code merely to make the scaffold compile.
5. Add regression tests for recovered parsing, model, storage, and export behavior before replacing more code.

The full source and smali files are in the expiring Actions artifact. Regenerate the workflow artifact if it has expired.
