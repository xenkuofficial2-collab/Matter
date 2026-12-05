/*
* Decompiled with Jsxer
* Version: 0
* JSXBIN 2.0
*/

function token16(s) {
s = String(s);
var h1 = 2166136261;
var h2 = 5381;
for (var i = 0; i < s.length; i += 1) { 
var c = s.charCodeAt(i);
h1 = (h1 ^ c) >>> 0;
h1 = (h1 * 16777619) >>> 0;
h2 = ((h2 << 5) + h2 + c) >>> 0;}
return ("00000000" + h1.toString(16)).slice(-8) + ("00000000" + h2.toString(16)).slice(-8);
}
function matterAE_licenseToken(key, email) {
return token16(MATTERAE_LIC_SALT + "|" + String(key) + "|" + String(email) + "|" + MATTERAE_LIC_SALT);
}
function matterAE_comboToken(key, email, type, expiry) {
return token16("mAE-combo-v2|" + MATTERAE_LIC_SALT + "|" + String(key) + "|" + String(email) + "|" + String(type) + "|" + String(expiry));
}
function matterAE_todayYYYYMMDD() {
var d = new Date();
var y = d.getFullYear();
var m = d.getMonth() + 1;
var day = d.getDate();
var mm = m < 10 ? "0" : "" + m;
var dd = day < 10 ? "0" : "" + day;
return "" + y + mm + dd;
}
function matterAE_formatExpiryDate(yyyymmdd) {
try {
var s = String(yyyymmdd);
if (s.length !== 8) { 
return s;
}
var months = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
var y = s.substring(0, 4);
var mi = parseInt(s.substring(4, 6), 10) - 1;
var d = parseInt(s.substring(6, 8), 10);
if ((mi < 0) || (mi > 11)) { 
return s;
}
return d + " " + months[mi] + " " + y;
} catch (e) {return String(yyyymmdd);
}
}
function matterAE_isLicensed() {
try {
if (!app.settings.haveSetting("MatterAE", "LicenseKey")) { 
return false;
}
var key = app.settings.getSetting("MatterAE", "LicenseKey");
if ((!key) || (String(key).length < 8)) { 
return false;
}
var email = app.settings.haveSetting("MatterAE", "UserEmail") ? app.settings.getSetting("MatterAE", "UserEmail") : "";
var type = app.settings.haveSetting("MatterAE", "LicenseType") ? String(app.settings.getSetting("MatterAE", "LicenseType")) : "";
if (!type) { 
if (!app.settings.haveSetting("MatterAE", "LcChk")) { 
return false;
}
var stored = app.settings.getSetting("MatterAE", "LcChk");
return stored === matterAE_licenseToken(key, email);
}
var expiry = app.settings.haveSetting("MatterAE", "LicenseExpiry") ? String(app.settings.getSetting("MatterAE", "LicenseExpiry")) : "";
if (!app.settings.haveSetting("MatterAE", "LcChk2")) { 
return false;
}
var stored2 = app.settings.getSetting("MatterAE", "LcChk2");
if (stored2 !== matterAE_comboToken(key, email, type, expiry)) { 
return false;
}
if (type === "edu") { 
if ((!expiry) || (String(expiry).length !== 8)) { 
return false;
}
if (matterAE_todayYYYYMMDD() > expiry) { 
return false;
}
}
return true;
} catch (e) {return false;
}
}
function matterAE_isLicensedJSON() {
try {
return JSON.stringify({licensed: matterAE_isLicensed()});
} catch (e) {return JSON.stringify({licensed: false});
}
}
function activateEduLicense(rawKey) {
try {
var input = String((rawKey) || ("")).replace(/^\s+/, "").replace(/\s+$/, "");
var badKeyMsg = "This is not a valid MatterAE educational key. Check that you pasted the whole key.";
if ((input.length < 5) || (input.substring(0, 4).toLowerCase() !== "edu-")) { 
return JSON.stringify({error: badKeyMsg});
}
var body = input.substring(4).toLowerCase();
var lastDash = body.lastIndexOf("-");
if (lastDash < 0) { 
return JSON.stringify({error: badKeyMsg});
}
var sig = body.substring(lastDash + 1);
var rest = body.substring(0, lastDash);
var secondDash = rest.lastIndexOf("-");
if (secondDash < 0) { 
return JSON.stringify({error: badKeyMsg});
}
var expiry = rest.substring(secondDash + 1);
var email = rest.substring(0, secondDash);
if ((((!email) || (sig.length !== 16)) || (!/^[0-9a-f]{16}$/.test(sig))) || (!/^[0-9]{8}$/.test(expiry))) { 
return JSON.stringify({error: badKeyMsg});
}
var expected = token16(MATTERAE_EDU_SALT + "|" + email + "|" + expiry + "|" + MATTERAE_EDU_SALT);
if (sig !== expected) { 
return JSON.stringify({error: badKeyMsg});
}
if (matterAE_todayYYYYMMDD() > expiry) { 
return JSON.stringify({error: "This educational license expired on " + matterAE_formatExpiryDate(expiry) + ". Renew it free at edu.matterae.com. Not a student anymore? Get a full license at pro.matterae.com.", expired: true, expiry: expiry});
}
var canonicalKey = "EDU-" + email + "-" + expiry + "-" + sig;
app.settings.saveSetting("MatterAE", "LicenseKey", canonicalKey);
app.settings.saveSetting("MatterAE", "UserEmail", email);
app.settings.saveSetting("MatterAE", "LicenseType", "edu");
app.settings.saveSetting("MatterAE", "LicenseExpiry", expiry);
app.settings.saveSetting("MatterAE", "LcChk2", matterAE_comboToken(canonicalKey, email, "edu", expiry));
app.settings.saveSetting("MatterAE", "LcChk", "");
return JSON.stringify({email: email, expiry: expiry, success: true});
} catch (e) {return JSON.stringify({error: "Could not activate educational key: " + e.message});
}
}
function saveMatterAELicense(key, email) {
try {
key = String((key) || (""));
email = String((email) || (""));
var existed = app.settings.haveSetting("MatterAE", "LicenseKey");
app.settings.saveSetting("MatterAE", "LicenseKey", key);
app.settings.saveSetting("MatterAE", "UserEmail", email);
app.settings.saveSetting("MatterAE", "LcChk", matterAE_licenseToken(key, email));
app.settings.saveSetting("MatterAE", "LicenseType", "");
app.settings.saveSetting("MatterAE", "LicenseExpiry", "");
app.settings.saveSetting("MatterAE", "LcChk2", "");
return JSON.stringify({overwritten: existed, success: true});
} catch (e) {return JSON.stringify({error: "Cannot save license: " + e.message});
}
}
function getMatterAELicense() {
try {
var key = "";
var email = "";
if (app.settings.haveSetting("MatterAE", "LicenseKey")) { 
key = app.settings.getSetting("MatterAE", "LicenseKey");
}
if (app.settings.haveSetting("MatterAE", "UserEmail")) { 
email = app.settings.getSetting("MatterAE", "UserEmail");
}
var type = "";
var expiry = "";
if (app.settings.haveSetting("MatterAE", "LicenseType")) { 
type = app.settings.getSetting("MatterAE", "LicenseType");
}
if (app.settings.haveSetting("MatterAE", "LicenseExpiry")) { 
expiry = app.settings.getSetting("MatterAE", "LicenseExpiry");
}
return JSON.stringify({email: email, expiry: expiry, key: key, type: type});
} catch (e) {return JSON.stringify({error: "Cannot read license: " + e.message});
}
}
function clearMatterAELicense() {
try {
app.settings.saveSetting("MatterAE", "LicenseKey", "");
app.settings.saveSetting("MatterAE", "UserEmail", "");
app.settings.saveSetting("MatterAE", "LcChk", "");
app.settings.saveSetting("MatterAE", "LicenseType", "");
app.settings.saveSetting("MatterAE", "LicenseExpiry", "");
app.settings.saveSetting("MatterAE", "LcChk2", "");
return JSON.stringify({success: true});
} catch (e) {return JSON.stringify({error: "Cannot clear license: " + e.message});
}
}
function setMatterAEUpdateDismissed(version) {
try {
app.settings.saveSetting("MatterAE", "UpdateDismissedVersion", String((version) || ("")));
return JSON.stringify({success: true});
} catch (e) {return JSON.stringify({error: "Cannot save dismissed version: " + e.message});
}
}
function getMatterAEUpdateDismissed() {
try {
var v = "";
if (app.settings.haveSetting("MatterAE", "UpdateDismissedVersion")) { 
v = app.settings.getSetting("MatterAE", "UpdateDismissedVersion");
}
return JSON.stringify({version: v});
} catch (e) {return JSON.stringify({error: "Cannot read dismissed version: " + e.message});
}
}
function matterAE_getScriptingSecurity() {
var info = {enabled: true, readable: false};
try {
var val = app.preferences.getPrefAsLong("Main Pref Section", "Pref_SCRIPTING_FILE_NETWORK_SECURITY");
info.readable = true;
info.enabled = val === 1;
} catch (e) {info.readable = false;
info.enabled = true;
}
return JSON.stringify(info);
}
function matterAE_fileIOTest() {
var info = {error: "", match: false, readBack: false, wrote: false};
var f = null;
try {
var folder = Folder.userData.fsName;
var path = folder + "/MatterAE_selftest.json";
var token = "matterae-" + new Date().getTime();
f = new File(path);
f.encoding = "UTF-8";
if (!f.open("w")) { 
info.error = "open-write-failed";
return JSON.stringify(info);
}
f.write(token);
f.close();
info.wrote = true;
if (!f.open("r")) { 
info.error = "open-read-failed";
return JSON.stringify(info);
}
var back = f.read();
f.close();
info.readBack = true;
info.match = back === token;
try {
f.remove();
} catch (eRem) {
}
} catch (e) {info.error = String((e) && (e.message) ? e.message : e);
try {
if (f) { 
f.close();
}
} catch (eC) {
}
}
return JSON.stringify(info);
}
function matterAE_openScriptingPrefs() {
var ell = String.fromCharCode(8230);
var variants = ["Scripting  Expressions" + ell, "Scripting Expressions" + ell, "Scripting  Expressions...", "Scripting Expressions...", "Scripting  Expressions", "Scripting Expressions"];
var cmdId = 0;
for (var i = 0; i < variants.length; i += 1) { 
try {
var id = app.findMenuCommandId(variants[i]);
if ((id) && (id > 0)) { 
cmdId = id;
break ;
}
} catch (e) {
}}
if (cmdId > 0) { 
try {
app.executeCommand(cmdId);
return JSON.stringify({cmdId: cmdId, opened: true});
} catch (e2) {return JSON.stringify({cmdId: cmdId, opened: false});
}
}
return JSON.stringify({cmdId: 0, opened: false});
}
function sampleEllipse(cx, cy, rx, ry, numPoints) {
var pts = [];
for (var i = 0; i < numPoints; i += 1) { 
var angle = (2 * Math.PI * i) / numPoints;
pts.push([cx + (rx * Math.cos(angle)), cy + (ry * Math.sin(angle))]);}
return pts;
}
function rectToVertices(cx, cy, w, h) {
var hw = w / 2;
var hh = h / 2;
return [[cx - hw, cy - hh], [cx + hw, cy - hh], [cx + hw, cy + hh], [cx - hw, cy + hh]];
}
function samplePolystar(cx, cy, points, innerRadius, outerRadius, rotationDeg, isPolygon) {
var pts = [];
var numVerts = isPolygon ? points : points * 2;
var angleStep = (Math.PI * 2) / numVerts;
var rotRad = (rotationDeg - 90) * (Math.PI / 180);
for (var i = 0; i < numVerts; i += 1) { 
var r = outerRadius;
if ((!isPolygon) && ((i % 2) !== 0)) { 
r = innerRadius;
}
var a = (i * angleStep) + rotRad;
pts.push([cx + (Math.cos(a) * r), cy + (Math.sin(a) * r)]);}
return pts;
}
function flattenPath(pathValue, segments) {
var verts = pathValue.vertices;
var inT = pathValue.inTangents;
var outT = pathValue.outTangents;
var isClosed = pathValue.closed;
var flat = [];
if (verts.length < 2) { 
return verts;
}
for (var i = 0; i < verts.length; i += 1) { 
var nextI = (i + 1) % verts.length;
if ((!isClosed) && (i === (verts.length - 1))) { 
flat.push(verts[i]);
break ;
}
var p0 = verts[i];
var p1 = [verts[i][0] + outT[i][0], verts[i][1] + outT[i][1]];
var p2 = [verts[nextI][0] + inT[nextI][0], verts[nextI][1] + inT[nextI][1]];
var p3 = verts[nextI];
if ((((outT[i][0] === 0) && (outT[i][1] === 0)) && (inT[nextI][0] === 0)) && (inT[nextI][1] === 0)) { 
flat.push(p0);
}
else {
var approxLen = Math.abs(p0[0] - p3[0]) + Math.abs(p0[1] - p3[1]);
var dynamicSegments = Math.max(3, Math.min(15, Math.ceil(approxLen / 10)));
for (var t = 0; t < 1; t += (1 / dynamicSegments)) { 
var mt = 1 - t;
var x = (mt * mt * mt * p0[0]) + (3 * mt * mt * t * p1[0]) + (3 * mt * t * t * p2[0]) + (t * t * t * p3[0]);
var y = (mt * mt * mt * p0[1]) + (3 * mt * mt * t * p1[1]) + (3 * mt * t * t * p2[1]) + (t * t * t * p3[1]);
flat.push([x, y]);}
}}
return flat;
}
function expandStrokeToVertices(points, strokeWidth, lineCap, lineJoin) {
var pts = [];
for (var d = 0; d < points.length; d += 1) { 
var q = points[d];
if (pts.length > 0) { 
var pl = pts[pts.length - 1];
var ddx = q[0] - pl[0];
var ddy = q[1] - pl[1];
if (((ddx * ddx) + (ddy * ddy)) < 1e-06) { 
continue ;
}
}
pts.push(q);}
if (pts.length < 2) { 
return points;
}
var halfWidth = strokeWidth / 2;
var leftSpine = [];
var rightSpine = [];
var startCap = [];
var endCap = [];
var capSegments = 6;
for (var i = 0; i < pts.length; i += 1) { 
var p = pts[i];
if (i === 0) { 
pNext = pts[i + 1];
dx = pNext[0] - p[0];
dy = pNext[1] - p[1];
len = Math.sqrt((dx * dx) + (dy * dy));
nx = -dy / len;
ny = dx / len;
tx = dx / len;
ty = dy / len;
if (lineCap === 3) { 
leftSpine.push([(p[0] + (nx * halfWidth)) - (tx * halfWidth), (p[1] + (ny * halfWidth)) - (ty * halfWidth)]);
rightSpine.push([(p[0] - (nx * halfWidth)) - (tx * halfWidth), (p[1] - (ny * halfWidth)) - (ty * halfWidth)]);
}
else if (lineCap === 2) {
leftSpine.push([p[0] + (nx * halfWidth), p[1] + (ny * halfWidth)]);
var angleB = Math.atan2(-ny, -nx);
for (var c = 1; c <= capSegments; c += 1) { 
var angle = angleB - ((c / (capSegments + 1)) * Math.PI);
startCap.push([p[0] + (Math.cos(angle) * halfWidth), p[1] + (Math.sin(angle) * halfWidth)]);}
rightSpine.push([p[0] - (nx * halfWidth), p[1] - (ny * halfWidth)]);
}
else {
leftSpine.push([p[0] + (nx * halfWidth), p[1] + (ny * halfWidth)]);
rightSpine.push([p[0] - (nx * halfWidth), p[1] - (ny * halfWidth)]);
}
}
else if (i === (pts.length - 1)) {
pPrev = pts[i - 1];
dx = p[0] - pPrev[0];
dy = p[1] - pPrev[1];
len = Math.sqrt((dx * dx) + (dy * dy));
nx = -dy / len;
ny = dx / len;
tx = dx / len;
ty = dy / len;
if (lineCap === 3) { 
leftSpine.push([p[0] + (nx * halfWidth) + (tx * halfWidth), p[1] + (ny * halfWidth) + (ty * halfWidth)]);
rightSpine.push([(p[0] - (nx * halfWidth)) + (tx * halfWidth), (p[1] - (ny * halfWidth)) + (ty * halfWidth)]);
}
else if (lineCap === 2) {
leftSpine.push([p[0] + (nx * halfWidth), p[1] + (ny * halfWidth)]);
var angleA = Math.atan2(ny, nx);
for (var c2 = 1; c2 <= capSegments; c2 += 1) { 
var angle2 = angleA - ((c2 / (capSegments + 1)) * Math.PI);
endCap.push([p[0] + (Math.cos(angle2) * halfWidth), p[1] + (Math.sin(angle2) * halfWidth)]);}
rightSpine.push([p[0] - (nx * halfWidth), p[1] - (ny * halfWidth)]);
}
else {
leftSpine.push([p[0] + (nx * halfWidth), p[1] + (ny * halfWidth)]);
rightSpine.push([p[0] - (nx * halfWidth), p[1] - (ny * halfWidth)]);
}
}
else {
pPrev = pts[i - 1];
pNext = pts[i + 1];
var dx1 = p[0] - pPrev[0];
var dy1 = p[1] - pPrev[1];
var len1 = Math.sqrt((dx1 * dx1) + (dy1 * dy1));
var nx1 = -dy1 / len1;
var ny1 = dx1 / len1;
var dx2 = pNext[0] - p[0];
var dy2 = pNext[1] - p[1];
var len2 = Math.sqrt((dx2 * dx2) + (dy2 * dy2));
var nx2 = -dy2 / len2;
var ny2 = dx2 / len2;
nx = nx1 + nx2;
ny = ny1 + ny2;
var nLen = Math.sqrt((nx * nx) + (ny * ny));
var dot = (((dx1 / len1) * dx2) / len2) + (((dy1 / len1) * dy2) / len2);
var miter = Math.sqrt(2 / Math.max(1 + dot, 0.1));
if (nLen > 0) { 
nx = (nx / nLen) * miter;
ny = (ny / nLen) * miter;
}
else {
nx = nx1;
ny = ny1;
}
var joinGap = Math.sqrt(((nx1 - nx2) * (nx1 - nx2)) + ((ny1 - ny2) * (ny1 - ny2))) * halfWidth;
var crossT = (dx1 * dy2) - (dy1 * dx2);
var wantJoin = ((lineJoin === 2) || (lineJoin === 3)) && (joinGap > 0.5);
if ((wantJoin) && (crossT < 0)) { 
leftSpine.push([p[0] + (nx1 * halfWidth), p[1] + (ny1 * halfWidth)]);
if (lineJoin === 2) { 
var aL1 = Math.atan2(ny1, nx1);
var aL2 = Math.atan2(ny2, nx2);
var dL = aL2 - aL1;
while (dL > Math.PI) {
dL -= (Math.PI * 2);
}
while (dL < -Math.PI) {
dL += (Math.PI * 2);
}
var stL = Math.ceil(Math.abs(dL) / 0.6);
if (stL < 1) { 
stL = 1;
}
for (var jL = 1; jL < stL; jL += 1) { 
var aLm = aL1 + (dL * (jL / stL));
leftSpine.push([p[0] + (Math.cos(aLm) * halfWidth), p[1] + (Math.sin(aLm) * halfWidth)]);}
}
leftSpine.push([p[0] + (nx2 * halfWidth), p[1] + (ny2 * halfWidth)]);
}
else {
leftSpine.push([p[0] + (nx * halfWidth), p[1] + (ny * halfWidth)]);
}
if ((wantJoin) && (crossT > 0)) { 
rightSpine.push([p[0] - (nx1 * halfWidth), p[1] - (ny1 * halfWidth)]);
if (lineJoin === 2) { 
var aR1 = Math.atan2(-ny1, -nx1);
var aR2 = Math.atan2(-ny2, -nx2);
var dR = aR2 - aR1;
while (dR > Math.PI) {
dR -= (Math.PI * 2);
}
while (dR < -Math.PI) {
dR += (Math.PI * 2);
}
var stR = Math.ceil(Math.abs(dR) / 0.6);
if (stR < 1) { 
stR = 1;
}
for (var jR = 1; jR < stR; jR += 1) { 
var aRm = aR1 + (dR * (jR / stR));
rightSpine.push([p[0] + (Math.cos(aRm) * halfWidth), p[1] + (Math.sin(aRm) * halfWidth)]);}
}
rightSpine.push([p[0] - (nx2 * halfWidth), p[1] - (ny2 * halfWidth)]);
}
else {
rightSpine.push([p[0] - (nx * halfWidth), p[1] - (ny * halfWidth)]);
}
}}
rightSpine.reverse();
return leftSpine.concat(endCap, rightSpine, startCap);
}
function findGroupStroke(groupContents) {
var res = {cap: 1, join: 1, width: 0};
try {
for (var i = 1; i <= groupContents.numProperties; i += 1) { 
var child = groupContents.property(i);
if (!child) { 
continue ;
}
if (child.matchName === "ADBE Vector Graphic - Stroke") { 
if (child.enabled === false) { 
continue ;
}
var w = 0;
try {
w = child.property("ADBE Vector Stroke Width").valueAtTime(0, false);
} catch (eW) {
}
if (w > res.width) { 
res.width = w;
try {
res.cap = child.property("ADBE Vector Stroke Line Cap").valueAtTime(0, false);
} catch (eC) {res.cap = 1;
}
try {
res.join = child.property("ADBE Vector Stroke Line Join").valueAtTime(0, false);
} catch (eJ) {res.join = 1;
}
}
}}
} catch (e) {
}
return res;
}
function findGroupFill(groupContents) {
try {
for (var i = 1; i <= groupContents.numProperties; i += 1) { 
var child = groupContents.property(i);
if (!child) { 
continue ;
}
if (child.matchName === "ADBE Vector Graphic - Fill") { 
if (child.enabled === false) { 
continue ;
}
return true;
}}
} catch (e) {
}
return false;
}
function getCompInfo() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
try {
return JSON.stringify({duration: comp.duration, fps: comp.frameRate, height: comp.height, id: comp.id, name: comp.name, width: comp.width});
} catch (eCi) {return "{\"error\":\"getCompInfo stringify failed\"}";
}
}
function setLayerLabel(compId, layerIndex, layerName, labelValue) {
try {
var comp = null;
if (compId) { 
for (var ci = 1; ci <= app.project.numItems; ci += 1) { 
var it = app.project.item(ci);
if ((it instanceof CompItem) && (it.id === compId)) { 
comp = it;
break ;
}}
}
if (!comp) { 
comp = app.project.activeItem;
}
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No composition for label change"});
}
var lbl = Math.round(labelValue);
if (lbl < 0) { 
lbl = 0;
}
if (lbl > 16) { 
lbl = 16;
}
var target = null;
try {
var byIdx = comp.layer(layerIndex);
if ((byIdx) && (byIdx.name === layerName)) { 
target = byIdx;
}
} catch (eIdx) {
}
if ((!target) && (layerName)) { 
for (var li = 1; li <= comp.numLayers; li += 1) { 
if (comp.layer(li).name === layerName) { 
target = comp.layer(li);
break ;
}}
}
if (!target) { 
try {
target = comp.layer(layerIndex);
} catch (eIdx2) {
}
}
if (!target) { 
return JSON.stringify({error: "Layer not found for label change"});
}
app.beginUndoGroup("MatterAE: Set Label");
try {
target.label = lbl;
} catch (eSet) {
}
app.endUndoGroup();
return JSON.stringify({label: lbl, ok: true});
} catch (e) {return JSON.stringify({error: "setLayerLabel failed: " + e.toString()});
}
}
function getCustomWorldPresets() {
try {
if (!app.settings.haveSetting("MatterAE", "CustomWorldPresets")) { 
return JSON.stringify({presets: {}});
}
var raw = app.settings.getSetting("MatterAE", "CustomWorldPresets");
var obj = JSON.parse(raw);
if ((!obj) || (typeof obj !== "object")) { 
obj = {};
}
return JSON.stringify({presets: obj});
} catch (e) {return JSON.stringify({error: "read failed: " + e.toString(), presets: {}});
}
}
function saveCustomWorldPresets(jsonString) {
try {
var obj = JSON.parse(jsonString);
if ((!obj) || (typeof obj !== "object")) { 
return JSON.stringify({error: "invalid presets payload"});
}
app.settings.saveSetting("MatterAE", "CustomWorldPresets", JSON.stringify(obj));
return JSON.stringify({success: true});
} catch (e) {return JSON.stringify({error: "save failed: " + e.toString()});
}
}
function extractShapeVertices(layer, comp, t) {
function getGroupTransform(groupProp) {
var tx = 0;
var ty = 0;
var rot = 0;
try {
var xform = groupProp.property("ADBE Vector Transform Group");
if (xform) { 
var p = xform.property("ADBE Vector Position").valueAtTime(tt, false);
tx = p[0];
ty = p[1];
rot = xform.property("ADBE Vector Rotation").valueAtTime(tt, false);
}
} catch (e) {
}
return {rot: rot, tx: tx, ty: ty};
}
function applyTransform(vertices, tx, ty, rotDeg) {
if (((tx === 0) && (ty === 0)) && (rotDeg === 0)) { 
return vertices;
}
var rotRad = rotDeg * (Math.PI / 180);
var cosR = Math.cos(rotRad);
var sinR = Math.sin(rotRad);
var out = [];
for (var i = 0; i < vertices.length; i += 1) { 
var x = vertices[i][0];
var y = vertices[i][1];
out.push([((x * cosR) - (y * sinR)) + tx, (x * sinR) + (y * cosR) + ty]);}
return out;
}
function walkProperties(prop, accumTx, accumTy, accumRot) {
if (!prop) { 
return;
}
for (var i = 1; i <= prop.numProperties; i += 1) { 
var child = prop.property(i);
if (!child) { 
continue ;
}
var mn = child.matchName;
if (mn === "ADBE Vector Shape - Group") { 
try {
var pd = child.property("ADBE Vector Shape").valueAtTime(tt, false);
if (((pd) && (pd.vertices)) && (pd.vertices.length >= 2)) { 
var strokeInfo = null;
if (pd.closed === false) { 
strokeInfo = findGroupStroke(prop);
if (strokeInfo.width <= 0) { 
var fbW = getMaxStrokeWidth(layer);
if (fbW > 0) { 
strokeInfo.width = fbW;
strokeInfo.cap = 1;
}
}
}
if ((pd.closed === false) && (strokeInfo.width > 0)) { 
var spine = flattenPath(pd, 12);
var expanded = expandStrokeToVertices(spine, strokeInfo.width, strokeInfo.cap, strokeInfo.join);
if (expanded.length >= 3) { 
expanded = applyTransform(expanded, accumTx, accumTy, accumRot);
results.push({closed: true, isStrokeExpansion: true, type: "path", vertices: expanded});
}
}
else {
if (pd.vertices.length >= 3) { 
var verts = flattenPath(pd, 12);
verts = applyTransform(verts, accumTx, accumTy, accumRot);
var pEntry = {closed: pd.closed, type: "path", vertices: verts};
if ((pd.closed === true) && (!findGroupFill(prop))) { 
var soInfo = findGroupStroke(prop);
if (soInfo.width > 0) { 
pEntry.strokeOnly = true;
pEntry.strokeOnlyWidth = soInfo.width;
pEntry.strokeOnlyJoin = soInfo.join;
}
}
results.push(pEntry);
}
}
}
} catch (e) {
}
}
else if (mn === "ADBE Vector Shape - Rect") {
try {
var rs = child.property("ADBE Vector Rect Size").valueAtTime(tt, false);
var rp = child.property("ADBE Vector Rect Position").valueAtTime(tt, false);
var verts = rectToVertices(rp[0], rp[1], rs[0], rs[1]);
verts = applyTransform(verts, accumTx, accumTy, accumRot);
var rEntry = {type: "rect", vertices: verts};
if (!findGroupFill(prop)) { 
var soR = findGroupStroke(prop);
if (soR.width > 0) { 
rEntry.strokeOnly = true;
rEntry.strokeOnlyWidth = soR.width;
rEntry.strokeOnlyJoin = soR.join;
}
}
results.push(rEntry);
} catch (e) {
}
}
else if (mn === "ADBE Vector Shape - Ellipse") {
try {
var es = child.property("ADBE Vector Ellipse Size").valueAtTime(tt, false);
try {
ep = child.property("ADBE Vector Ellipse Position").valueAtTime(tt, false);
} catch (x) {ep = [0, 0];
}
var verts = sampleEllipse(ep[0], ep[1], es[0] / 2, es[1] / 2, 24);
verts = applyTransform(verts, accumTx, accumTy, accumRot);
var eEntry = {type: "ellipse", vertices: verts};
if (!findGroupFill(prop)) { 
var soE = findGroupStroke(prop);
if (soE.width > 0) { 
eEntry.strokeOnly = true;
eEntry.strokeOnlyWidth = soE.width;
eEntry.strokeOnlyJoin = soE.join;
}
}
results.push(eEntry);
} catch (e) {
}
}
else if (mn === "ADBE Vector Shape - Star") {
try {
var starPts = child.property("ADBE Vector Star Points").valueAtTime(tt, false);
var outR = child.property("ADBE Vector Star Outer Radius").valueAtTime(tt, false);
var isPoly = false;
try {
isPoly = child.property("ADBE Vector Star Type").valueAtTime(tt, false) === 2;
} catch (e) {
}
var inR = outR * 0.5;
if (!isPoly) { 
try {
inR = child.property("ADBE Vector Star Inner Radius").valueAtTime(tt, false);
} catch (e) {
}
}
var starPos = [0, 0];
try {
starPos = child.property("ADBE Vector Star Position").valueAtTime(tt, false);
} catch (e) {
}
var starRot = 0;
try {
starRot = child.property("ADBE Vector Star Rotation").valueAtTime(tt, false);
} catch (e) {
}
var verts = samplePolystar(starPos[0], starPos[1], starPts, inR, outR, starRot, isPoly);
verts = applyTransform(verts, accumTx, accumTy, accumRot);
results.push({type: isPoly ? "polygon" : "star", vertices: verts});
} catch (e) {
}
}
else if (mn === "ADBE Vector Group") {
var gt = getGroupTransform(child);
var parentRotRad = accumRot * (Math.PI / 180);
var cosP = Math.cos(parentRotRad);
var sinP = Math.sin(parentRotRad);
var newTx = (accumTx + (gt.tx * cosP)) - (gt.ty * sinP);
var newTy = accumTy + (gt.tx * sinP) + (gt.ty * cosP);
var newRot = accumRot + gt.rot;
walkProperties(child, newTx, newTy, newRot);
}
else {
if ((mn === "ADBE Vectors Group") || (child.numProperties > 0)) { 
walkProperties(child, accumTx, accumTy, accumRot);
}
}}
}
var tt = (t === undefined) || (t === null) ? 0 : t;
var results = [];
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e) {return results;
}
if ((!contents) || (contents.numProperties === 0)) { 
return results;
}
walkProperties(contents, 0, 0, 0);
return results;
}
function extractMaskVertices(layer, comp, t) {
var tt = (t === undefined) || (t === null) ? 0 : t;
var results = [];
try {
mg = layer.property("ADBE Mask Parade");
} catch (e) {return results;
}
if ((!mg) || (mg.numProperties === 0)) { 
return results;
}
for (var m = 1; m <= mg.numProperties; m += 1) { 
try {
var mask = mg.property(m);
var mp = mask.property("ADBE Mask Shape").valueAtTime(tt, false);
if (((mp) && (mp.vertices)) && (mp.vertices.length >= 3)) { 
results.push({closed: mp.closed, name: mask.name, type: "mask", vertices: flattenPath(mp, 12)});
}
} catch (e) {
}}
return results;
}
function transformVerticesToCompSpace(vertices, layer, comp, scaleOverride, t) {
var tt = (t === undefined) || (t === null) ? 0 : t;
var pos = layer.transform.position.valueAtTime(tt, false);
var anchor = layer.transform.anchorPoint.valueAtTime(tt, false);
var scale = (scaleOverride !== undefined) && (scaleOverride !== null) ? scaleOverride : layer.transform.scale.valueAtTime(tt, false);
var rotRad = layer.transform.rotation.valueAtTime(tt, false) * (Math.PI / 180);
var sx = scale[0] / 100;
var sy = scale[1] / 100;
var cosR = Math.cos(rotRad);
var sinR = Math.sin(rotRad);
var out = [];
for (var i = 0; i < vertices.length; i += 1) { 
var lx = (vertices[i][0] - anchor[0]) * sx;
var ly = (vertices[i][1] - anchor[1]) * sy;
out.push([(pos[0] + (lx * cosR)) - (ly * sinR), pos[1] + (lx * sinR) + (ly * cosR)]);}
return out;
}
function _bezierPathCmdId() {
var variants = ["Convert To Bezier Path", "Convert to Bezier Path", "In B" + String.fromCharCode(233) + "zier-Pfad umwandeln"];
var cmdId = 0;
for (var i = 0; i < variants.length; i += 1) { 
try {
var id = app.findMenuCommandId(variants[i]);
if ((id) && (id > 0)) { 
cmdId = id;
break ;
}
} catch (e) {
}}
if ((!cmdId) || (cmdId <= 0)) { 
cmdId = 3736;
}
return cmdId;
}
function _textToShapesCmdId() {
var variants = ["Create Shapes from Text", "Formen aus Text erstellen"];
var cmdId = 0;
for (var i = 0; i < variants.length; i += 1) { 
try {
var id = app.findMenuCommandId(variants[i]);
if ((id) && (id > 0)) { 
cmdId = id;
break ;
}
} catch (e) {
}}
if ((!cmdId) || (cmdId <= 0)) { 
cmdId = 3781;
}
return cmdId;
}
function _maeDeselectAllLayers(comp) {
if (!comp) { 
return;
}
for (var dsl = 1; dsl <= comp.numLayers; dsl += 1) { 
try {
comp.layer(dsl).selected = false;
} catch (eDsl) {
}}
}
function _focusActiveComp(comp) {
try {
if (app.activate) { 
app.activate();
}
} catch (e) {
}
try {
if ((comp) && (comp.openInViewer)) { 
comp.openInViewer();
}
} catch (e) {
}
}
function _activateAppOnly() {
try {
if (app.activate) { 
app.activate();
}
} catch (e) {
}
}
function convertShapesToBezierAndExtract(layer, comp) {
_activateAppOnly();
var tempLayer = layer.duplicate();
tempLayer.name = "__MATTER_TEMP_CONVERT";
for (var j = 1; j <= comp.numLayers; j += 1) { 
comp.layer(j).selected = false;}
tempLayer.selected = true;
try {
app.executeCommand(_bezierPathCmdId());
} catch (e) {
}
var vertices = extractShapeVertices(tempLayer, comp);
tempLayer.remove();
return vertices;
}
function convertAllShapesToBezier() {
function walkAndConvert(prop) {
for (var j = prop.numProperties; j >= 1; j--) { 
var child = prop.property(j);
if (!child) { 
continue ;
}
var mn = child.matchName;
if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
_maeDeselectAllLayers(comp);
child.selected = true;
try {
var cmdId = _bezierPathCmdId();
if (cmdId > 0) { 
app.executeCommand(cmdId);
convertedCount++;
try {
child.remove();
} catch (err) {
}
}
} catch (e) {
}
}
else {
if (((mn === "ADBE Vectors Group") || (mn === "ADBE Vector Group")) || (child.numProperties > 0)) { 
walkAndConvert(child);
}
}}
}
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
_activateAppOnly();
app.beginUndoGroup("MatterAE: Convert Shapes");
var convertedCount = 0;
for (var i = 1; i <= comp.numLayers; i += 1) { 
var layer = comp.layer(i);
if (layer.enabled === false) { 
continue ;
}
if (layer instanceof ShapeLayer) { 
var contents = layer.property("ADBE Root Vectors Group");
if (contents) { 
walkAndConvert(contents);
}
}}
app.endUndoGroup();
return JSON.stringify({count: convertedCount, success: true});
}
function _maeContainsParametricShape(prop) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var c = prop.property(i);
if (!c) { 
continue ;
}
var mn = c.matchName;
if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
return true;
}
if (((c.numProperties) && (c.numProperties > 0)) && (_maeContainsParametricShape(c))) { 
return true;
}}
return false;
}
function _maeShapeLayerHasParametric(layer) {
if (!(layer instanceof ShapeLayer)) { 
return false;
}
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e) {return false;
}
if (!contents) { 
return false;
}
return _maeContainsParametricShape(contents);
}
function countSelectedParametricLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var l = comp.selectedLayers[i];
if ((l.enabled) && (_maeShapeLayerHasParametric(l))) { 
count++;
}}
return JSON.stringify({count: count});
}
function countAllParametricLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 1; i <= comp.numLayers; i += 1) { 
var l = comp.layer(i);
if ((l.enabled) && (_maeShapeLayerHasParametric(l))) { 
count++;
}}
return JSON.stringify({count: count});
}
function convertSelectedShapesToBezier() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var selected = [];
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
selected.push(comp.selectedLayers[i]);}
var targets = [];
for (var i = 0; i < selected.length; i += 1) { 
if ((selected[i].enabled) && (_maeShapeLayerHasParametric(selected[i]))) { 
targets.push(selected[i]);
}}
if (targets.length === 0) { 
return JSON.stringify({count: 0, success: true});
}
_activateAppOnly();
app.beginUndoGroup("MatterAE: Convert Selected Shapes");
var convertedCount = 0;
try {
for (var i = 0; i < targets.length; i += 1) { 
convertedCount += _maeConvertParametricInLayer(targets[i]);}
} catch (e) {
}
for (var i = 1; i <= comp.numLayers; i += 1) { 
comp.layer(i).selected = false;}
for (var i = 0; i < selected.length; i += 1) { 
try {
selected[i].selected = true;
} catch (eS) {
}}
app.endUndoGroup();
return JSON.stringify({count: convertedCount, success: true});
}
function propHasLiveExpression(prop) {
try {
return (prop.expressionEnabled === true) && (prop.expression !== "");
} catch (e) {return false;
}
}
function expressionValueVaries(prop, t0, t1) {
if ((t1 - t0) <= 0.001) { 
return false;
}
var STEPS = 8;
var base = null;
for (var s = 0; s <= STEPS; s += 1) { 
var t = t0 + ((t1 - t0) * (s / STEPS));
try {
v = prop.valueAtTime(t, false);
} catch (e) {continue ;
}
var arr = v instanceof Array ? v : [v];
if (base === null) { 
base = arr;
continue ;
}
var n = arr.length < base.length ? arr.length : base.length;
for (var c = 0; c < n; c += 1) { 
if (Math.abs(arr[c] - base[c]) > 1e-04) { 
return true;
}}}
return false;
}
function getLayerAnimationData(layer, comp) {
var posProp = layer.transform.position;
var rotProp = layer.transform.rotation;
var scaleProp = layer.transform.scale;
var hasPos = posProp.numKeys > 0;
var hasRot = rotProp.numKeys > 0;
var hasScale = scaleProp.numKeys > 0;
var fallbackStart = 0;
var fallbackEnd = comp.duration;
try {
if ((comp.workAreaDuration > 0) && (Math.abs(comp.workAreaDuration - comp.duration) > 0.01)) { 
fallbackStart = comp.workAreaStart;
fallbackEnd = comp.workAreaStart + comp.workAreaDuration;
}
} catch (eWA) {
}
var exprPos = ((!hasPos) && (propHasLiveExpression(posProp))) && (expressionValueVaries(posProp, fallbackStart, fallbackEnd));
var exprRot = ((!hasRot) && (propHasLiveExpression(rotProp))) && (expressionValueVaries(rotProp, fallbackStart, fallbackEnd));
var exprScale = ((!hasScale) && (propHasLiveExpression(scaleProp))) && (expressionValueVaries(scaleProp, fallbackStart, fallbackEnd));
var needFallbackWindow = ((exprPos) || (exprRot)) || (exprScale);
if ((((!hasPos) && (!hasRot)) && (!hasScale)) && (!needFallbackWindow)) { 
return null;
}
var firstKeyTime = null;
var lastKeyTime = null;
if (hasPos) { 
firstKeyTime = posProp.keyTime(1);
lastKeyTime = posProp.keyTime(posProp.numKeys);
}
if (hasRot) { 
var rFirst = rotProp.keyTime(1);
var rLast = rotProp.keyTime(rotProp.numKeys);
if ((firstKeyTime === null) || (rFirst < firstKeyTime)) { 
firstKeyTime = rFirst;
}
if ((lastKeyTime === null) || (rLast > lastKeyTime)) { 
lastKeyTime = rLast;
}
}
if (hasScale) { 
var sFirst = scaleProp.keyTime(1);
var sLast = scaleProp.keyTime(scaleProp.numKeys);
if ((firstKeyTime === null) || (sFirst < firstKeyTime)) { 
firstKeyTime = sFirst;
}
if ((lastKeyTime === null) || (sLast > lastKeyTime)) { 
lastKeyTime = sLast;
}
}
if ((!needFallbackWindow) && (firstKeyTime !== null)) { 
if (((((hasPos) && (propHasLiveExpression(posProp))) && ((expressionValueVaries(posProp, lastKeyTime, fallbackEnd)) || (expressionValueVaries(posProp, fallbackStart, firstKeyTime)))) || (((hasRot) && (propHasLiveExpression(rotProp))) && ((expressionValueVaries(rotProp, lastKeyTime, fallbackEnd)) || (expressionValueVaries(rotProp, fallbackStart, firstKeyTime))))) || (((hasScale) && (propHasLiveExpression(scaleProp))) && ((expressionValueVaries(scaleProp, lastKeyTime, fallbackEnd)) || (expressionValueVaries(scaleProp, fallbackStart, firstKeyTime))))) { 
needFallbackWindow = true;
}
}
if (needFallbackWindow) { 
if ((firstKeyTime === null) || (fallbackStart < firstKeyTime)) { 
firstKeyTime = fallbackStart;
}
if ((lastKeyTime === null) || (fallbackEnd > lastKeyTime)) { 
lastKeyTime = fallbackEnd;
}
}
var fps = comp.frameRate;
var totalFrames = Math.ceil((lastKeyTime - firstKeyTime) * fps);
if (totalFrames <= 0) { 
return null;
}
var animData = [];
var lastPos = null;
var lastRot = null;
var lastSc = null;
for (var f = 0; f <= totalFrames; f += 1) { 
var t = firstKeyTime + (f / fps);
try {
pos = posProp.valueAtTime(t, false);
} catch (ePos) {if (lastPos !== null) { 
pos = lastPos;
}
else {
try {
pos = posProp.valueAtTime(t, true);
} catch (eP2) {pos = [0, 0];
}
}
}
try {
rot = rotProp.valueAtTime(t, false);
} catch (eRot) {if (lastRot !== null) { 
rot = lastRot;
}
else {
try {
rot = rotProp.valueAtTime(t, true);
} catch (eR2) {rot = 0;
}
}
}
try {
sc = scaleProp.valueAtTime(t, false);
} catch (eSc) {if (lastSc !== null) { 
sc = lastSc;
}
else {
try {
sc = scaleProp.valueAtTime(t, true);
} catch (eS2) {sc = [100, 100];
}
}
}
lastPos = pos;
lastRot = rot;
lastSc = sc;
animData.push({rotation: rot, scaleX: sc[0], scaleY: sc[1], x: pos[0], y: pos[1]});}
return {endTime: lastKeyTime, fps: fps, frames: animData, startTime: firstKeyTime};
}
function getMaxStrokeWidth(layer) {
var maxW = 0;
try {
function walkStrokes(prop) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var child = prop.property(i);
if (!child) { 
continue ;
}
if (child.matchName === "ADBE Vector Graphic - Stroke") { 
try {
if (child.enabled !== false) { 
var w = child.property("ADBE Vector Stroke Width").valueAtTime(0, false);
if (w > maxW) { 
maxW = w;
}
}
} catch (e) {
}
}
else {
if (child.numProperties > 0) { 
walkStrokes(child);
}
}}
}
var contents = layer.property("ADBE Root Vectors Group");
if (!contents) { 
return 0;
}
walkStrokes(contents);
} catch (e) {
}
return maxW;
}
function getLayerPaintInfo(layer) {
var info = {fillColor: null, strokeColor: null};
try {
function walkPaint(prop) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var child = prop.property(i);
if (!child) { 
continue ;
}
if (child.matchName === "ADBE Vector Graphic - Fill") { 
if ((child.enabled !== false) && (info.fillColor === null)) { 
try {
var fc = child.property("ADBE Vector Fill Color").valueAtTime(0, false);
info.fillColor = [fc[0], fc[1], fc[2]];
} catch (eF) {
}
}
}
else if (child.matchName === "ADBE Vector Graphic - Stroke") {
if (child.enabled !== false) { 
var w = 0;
try {
w = child.property("ADBE Vector Stroke Width").valueAtTime(0, false);
} catch (eW) {
}
if (w > bestStrokeW) { 
bestStrokeW = w;
try {
var sc = child.property("ADBE Vector Stroke Color").valueAtTime(0, false);
info.strokeColor = [sc[0], sc[1], sc[2]];
} catch (eS) {
}
}
}
}
else {
if (child.numProperties > 0) { 
walkPaint(child);
}
}}
}
var contents = layer.property("ADBE Root Vectors Group");
if (!contents) { 
return info;
}
var bestStrokeW = -1;
walkPaint(contents);
} catch (e) {
}
return info;
}
function getSelectedLayersPhysicsData() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
if (comp.selectedLayers.length === 0) { 
return JSON.stringify({error: "No layers selected"});
}
var layers = [];
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
layers.push(comp.selectedLayers[i]);}
app.beginUndoGroup("MatterAE: Read Layers");
try {
outSel = processLayersForPhysics(layers, comp);
} catch (eImp) {app.endUndoGroup();
return JSON.stringify({error: "Layer read failed: " + eImp.toString()});
}
app.endUndoGroup();
return outSel;
}
function matterAE_importAlphaAdapterLayers(specJson) {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var spec = null;
try {
if (specJson) { 
spec = JSON.parse(specJson);
}
} catch (eSpec) {spec = null;
}
var layers = [];
if ((spec) && (spec.length)) { 
for (var s = 0; s < spec.length; s += 1) { 
var lyr = _maeResolveLayerByIndexName(comp, spec[s].index, spec[s].name);
if ((((lyr) && (lyr instanceof AVLayer)) && (!(lyr instanceof ShapeLayer))) && (!(lyr instanceof TextLayer))) { 
layers.push(lyr);
}}
}
else {
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var l = comp.selectedLayers[i];
if (((l instanceof AVLayer) && (!(l instanceof ShapeLayer))) && (!(l instanceof TextLayer))) { 
layers.push(l);
}}
}
if (layers.length === 0) { 
return JSON.stringify({error: "No footage or precomp layer to import as an animated collider."});
}
app.beginUndoGroup("MatterAE: Import Animated Collider");
try {
out = processLayersForPhysics(layers, comp, true);
} catch (eImp) {app.endUndoGroup();
return JSON.stringify({error: "Animated collider import failed: " + eImp.toString()});
}
app.endUndoGroup();
return out;
}
function getAllLayersPhysicsData() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
if (comp.numLayers === 0) { 
return JSON.stringify({error: "No layers in composition"});
}
var layers = [];
for (var i = 1; i <= comp.numLayers; i += 1) { 
layers.push(comp.layer(i));}
app.beginUndoGroup("MatterAE: Read Layers");
try {
outAll = processLayersForPhysics(layers, comp);
} catch (eImpA) {app.endUndoGroup();
return JSON.stringify({error: "Layer read failed: " + eImpA.toString()});
}
app.endUndoGroup();
return outAll;
}
function matterAE_listProjectComps() {
try {
var out = [];
for (var i = 1; i <= app.project.numItems; i += 1) { 
var it = app.project.item(i);
if (!(it instanceof CompItem)) { 
continue ;
}
if (it.name === "__MatterAE_Saves") { 
continue ;
}
out.push({fps: it.frameRate, height: it.height, id: it.id, name: it.name, numLayers: it.numLayers, width: it.width});}
return JSON.stringify({comps: out});
} catch (e) {return JSON.stringify({error: "listProjectComps failed: " + e.toString()});
}
}
function getLayersFromComp(compId, selectedOnly) {
try {
var comp = null;
for (var i = 1; i <= app.project.numItems; i += 1) { 
var it = app.project.item(i);
if ((it instanceof CompItem) && (it.id === compId)) { 
comp = it;
break ;
}}
if (!comp) { 
return JSON.stringify({error: "Composition not found"});
}
if (comp.numLayers === 0) { 
return JSON.stringify({error: "That composition has no layers"});
}
var layers = [];
if ((selectedOnly) && (comp.selectedLayers.length > 0)) { 
for (var j = 0; j < comp.selectedLayers.length; j += 1) { 
layers.push(comp.selectedLayers[j]);}
}
else {
for (var j = 1; j <= comp.numLayers; j += 1) { 
layers.push(comp.layer(j));}
}
var prevActive = app.project.activeItem;
try {
comp.openInViewer();
} catch (eOpen) {
}
app.beginUndoGroup("MatterAE: Read Layers From Comp");
try {
arrStr = processLayersForPhysics(layers, comp);
} catch (eImp) {app.endUndoGroup();
try {
if ((prevActive) && (prevActive.openInViewer)) { 
prevActive.openInViewer();
}
} catch (eR1) {
}
return JSON.stringify({error: "Layer read failed: " + eImp.toString()});
}
app.endUndoGroup();
try {
if ((prevActive) && (prevActive.openInViewer)) { 
prevActive.openInViewer();
}
} catch (eR2) {
}
var arr = JSON.parse(arrStr);
return JSON.stringify({comp: {fps: comp.frameRate, height: comp.height, name: comp.name, width: comp.width}, layers: arr});
} catch (e) {return JSON.stringify({error: "getLayersFromComp failed: " + e.toString()});
}
}
function getAlphaTraceInfo(layer) {
var info = null;
try {
if (!(layer instanceof AVLayer)) { 
return null;
}
try {
if (layer.adjustmentLayer === true) { 
return null;
}
} catch (eAdj) {
}
var src = layer.source;
if ((!src) || (!(src instanceof FootageItem))) { 
return null;
}
if (src.footageMissing === true) { 
return null;
}
var ms = src.mainSource;
if ((!ms) || (!(ms instanceof FileSource))) { 
return null;
}
if (ms.isStill !== true) { 
return null;
}
if (ms.hasAlpha !== true) { 
return null;
}
try {
if (ms.alphaMode === AlphaMode.IGNORE) { 
return null;
}
} catch (eAM) {
}
var f = src.file;
if ((!f) || (!f.exists)) { 
return null;
}
var inverted = false;
try {
inverted = ms.invertAlpha === true;
} catch (eIA) {
}
info = {bytes: f.length, height: src.height, invertAlpha: inverted, path: f.fsName, width: src.width};
} catch (e) {info = null;
}
return info;
}
function _maeIsAlphaAdapterCandidate(layer) {
try {
if (!(layer instanceof AVLayer)) { 
return false;
}
if (layer instanceof ShapeLayer) { 
return false;
}
if (layer instanceof TextLayer) { 
return false;
}
try {
if (layer.adjustmentLayer === true) { 
return false;
}
} catch (eAdj) {
}
var src = layer.source;
if (!src) { 
return false;
}
if (src instanceof CompItem) { 
return true;
}
if (src instanceof FootageItem) { 
if (src.footageMissing === true) { 
return false;
}
var ms = src.mainSource;
if (!ms) { 
return false;
}
if (ms.hasAlpha !== true) { 
return false;
}
try {
if (ms.alphaMode === AlphaMode.IGNORE) { 
return false;
}
} catch (eAM) {
}
return true;
}
return false;
} catch (e) {return false;
}
}
function _maePropIsAnimated(prop, t0, t1) {
if (!prop) { 
return false;
}
try {
if (prop.numKeys > 0) { 
return true;
}
} catch (eK) {
}
if ((propHasLiveExpression(prop)) && (expressionValueVaries(prop, t0, t1))) { 
return true;
}
return false;
}
function _maeContainsAnimatedShapePath(prop, t0, t1) {
if (!prop) { 
return false;
}
if ((prop.matchName === "ADBE Vector Shape") && (_maePropIsAnimated(prop, t0, t1))) { 
return true;
}
var n = 0;
try {
n = prop.numProperties;
} catch (eN) {n = 0;
}
for (var i = 1; i <= n; i += 1) { 
if (_maeContainsAnimatedShapePath(prop.property(i), t0, t1)) { 
return true;
}}
return false;
}
function _maeShapeTrackSource(layer, comp) {
var t0 = 0;
var t1 = comp.duration;
var mg = null;
try {
mg = layer.property("ADBE Mask Parade");
} catch (eMP) {mg = null;
}
if ((mg) && (mg.numProperties > 0)) { 
for (var m = 1; m <= mg.numProperties; m += 1) { 
var msProp = null;
try {
msProp = mg.property(m).property("ADBE Mask Shape");
} catch (eMS) {msProp = null;
}
if (_maePropIsAnimated(msProp, t0, t1)) { 
return "mask";
}}
}
if (layer instanceof ShapeLayer) { 
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (eRV) {contents = null;
}
if ((contents) && (_maeContainsAnimatedShapePath(contents, t0, t1))) { 
return "shapePath";
}
}
return null;
}
function processLayersForPhysics(layersArray, comp, forceAlpha) {
var layerData = [];
var asAlpha = forceAlpha === true;
for (var i = 0; i < layersArray.length; i += 1) { 
var layer = layersArray[i];
var hasMasks = false;
try {
hasMasks = layer.property("ADBE Mask Parade").numProperties > 0;
} catch (e) {
}
var alphaTrace = null;
if (((!asAlpha) && (!hasMasks)) && (!(layer instanceof ShapeLayer))) { 
alphaTrace = getAlphaTraceInfo(layer);
}
var isCompatible = (((asAlpha) || (layer instanceof ShapeLayer)) || (hasMasks)) || (alphaTrace !== null);
var lblIdx = 0;
try {
lblIdx = layer.label;
} catch (eLbl) {
}
var paintInfo = layer instanceof ShapeLayer ? getLayerPaintInfo(layer) : {fillColor: null, strokeColor: null};
var data = {anchorPoint: [layer.transform.anchorPoint.valueAtTime(0, false)[0], layer.transform.anchorPoint.valueAtTime(0, false)[1]], animData: null, enabled: layer.enabled === false ? false : true, fillColor: paintInfo.fillColor, id: layer.name, inPoint: layer.inPoint, index: layer.index, isCompatible: isCompatible, isText: layer instanceof TextLayer, label: lblIdx, name: layer.name, outPoint: layer.outPoint, position: [layer.transform.position.valueAtTime(0, false)[0], layer.transform.position.valueAtTime(0, false)[1]], rotation: layer.transform.rotation.valueAtTime(0, false), scale: [layer.transform.scale.valueAtTime(0, false)[0], layer.transform.scale.valueAtTime(0, false)[1]], shapes: [], sourceType: "none", strokeColor: paintInfo.strokeColor, strokeWidth: layer instanceof ShapeLayer ? getMaxStrokeWidth(layer) : 0};
try {
if (typeof layer.id === "number") { 
data.aeLayerId = layer.id;
}
} catch (eLid) {
}
if (alphaTrace) { 
data.alphaTrace = alphaTrace;
}
if (!isCompatible) { 
data.sourceType = "incompatible";
if (_maeIsAlphaAdapterCandidate(layer)) { 
data.alphaCandidate = true;
}
layerData.push(data);
continue ;
}
var _dfSrc = _maeShapeTrackSource(layer, comp);
if (_dfSrc) { 
data.shapeTrackAvailable = true;
data.shapeTrackSource = _dfSrc;
}
if (asAlpha) { 
data.shapeTrackAvailable = true;
data.shapeTrackSource = "alpha";
data.alphaAdapter = true;
}
var anim = getLayerAnimationData(layer, comp);
if (anim) { 
data.animData = anim;
}
var scaleOverride = null;
var ZERO_SCALE_EPS = 2;
if ((((data.animData) && (data.animData.frames)) && (data.animData.frames.length > 0)) && ((Math.abs(data.scale[0]) < ZERO_SCALE_EPS) || (Math.abs(data.scale[1]) < ZERO_SCALE_EPS))) { 
var refSX = 100;
var refSY = 100;
var bestMag = -1;
var zframes = data.animData.frames;
for (var zf = 0; zf < zframes.length; zf += 1) { 
var zfsx = zframes[zf].scaleX;
var zfsy = zframes[zf].scaleY;
if ((zfsx === undefined) || (zfsy === undefined)) { 
continue ;
}
if ((Math.abs(zfsx) < ZERO_SCALE_EPS) || (Math.abs(zfsy) < ZERO_SCALE_EPS)) { 
continue ;
}
var mag = Math.abs(zfsx) + Math.abs(zfsy);
if (mag > bestMag) { 
bestMag = mag;
refSX = zfsx;
refSY = zfsy;
}}
scaleOverride = [refSX, refSY];
data.scale = [refSX, refSY];
}
var r = null;
var rValid = false;
try {
r = layer.sourceRectAtTime(0, false);
if (((r) && (r.width !== 0)) && (r.height !== 0)) { 
rValid = true;
}
} catch (e) {r = null;
rValid = false;
}
if (rValid) { 
srCx = r.left + (r.width / 2);
srCy = r.top + (r.height / 2);
}
else {
var ap = [0, 0];
try {
ap = layer.transform.anchorPoint.valueAtTime(0, false);
} catch (e2) {
}
srCx = ap[0];
srCy = ap[1];
}
var masks = asAlpha ? [] : extractMaskVertices(layer, comp);
if (masks.length > 0) { 
data.sourceType = "mask";
for (var ms = 0; ms < masks.length; ms += 1) { 
data.shapes.push({closed: masks[ms].closed, localVertices: masks[ms].vertices, type: masks[ms].type, vertices: transformVerticesToCompSpace(masks[ms].vertices, layer, comp, scaleOverride)});}
}
if (((!asAlpha) && (data.shapes.length === 0)) && (layer instanceof ShapeLayer)) { 
var shapes = extractShapeVertices(layer, comp);
if (shapes.length === 0) { 
var bezierShapes = convertShapesToBezierAndExtract(layer, comp);
if (bezierShapes.length > 0) { 
shapes = bezierShapes;
}
}
if (shapes.length > 0) { 
data.sourceType = shapes[0].type === "path" ? "shapePath" : "parametric";
for (var sr = 0; sr < shapes.length; sr += 1) { 
var rawVerts = shapes[sr].vertices;
data.shapes.push({closed: shapes[sr].closed !== undefined ? shapes[sr].closed : true, isStrokeExpansion: shapes[sr].isStrokeExpansion === true, localVertices: rawVerts, strokeOnly: shapes[sr].strokeOnly === true, strokeOnlyJoin: (shapes[sr].strokeOnlyJoin) || (1), strokeOnlyWidth: (shapes[sr].strokeOnlyWidth) || (0), type: shapes[sr].type, vertices: transformVerticesToCompSpace(rawVerts, layer, comp, scaleOverride)});}
}
}
if (data.shapes.length === 0) { 
if (rValid) { 
bx = r.left;
by = r.top;
bw = r.width;
bh = r.height;
}
else {
bw = 100;
bh = 100;
bx = srCx - (bw / 2);
by = srCy - (bh / 2);
}
var bv = [[bx, by], [bx + bw, by], [bx + bw, by + bh], [bx, by + bh]];
data.sourceType = "bbox";
data.shapes.push({closed: true, localVertices: bv, type: "bbox", vertices: transformVerticesToCompSpace(bv, layer, comp, scaleOverride)});
}
layerData.push(data);}
return JSON.stringify(layerData);
}
function _maeCollectVectorShapeProps(prop, out) {
if (!prop) { 
return;
}
if (prop.matchName === "ADBE Vector Shape") { 
out.push(prop);
return;
}
var n = 0;
try {
n = prop.numProperties;
} catch (e) {n = 0;
}
for (var i = 1; i <= n; i += 1) { 
_maeCollectVectorShapeProps(prop.property(i), out);}
}
function _maeCollectShapeProps(layer, source) {
var props = [];
if (source === "mask") { 
var mg = null;
try {
mg = layer.property("ADBE Mask Parade");
} catch (e) {mg = null;
}
if (mg) { 
for (var m = 1; m <= mg.numProperties; m += 1) { 
try {
var sp = mg.property(m).property("ADBE Mask Shape");
if (sp) { 
props.push(sp);
}
} catch (eM) {
}}
}
}
else {
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e) {contents = null;
}
_maeCollectVectorShapeProps(contents, props);
}
return props;
}
function _maeShapeTrackWindow(shapeProps, comp) {
var fallbackStart = 0;
var fallbackEnd = comp.duration;
try {
if ((comp.workAreaDuration > 0) && (Math.abs(comp.workAreaDuration - comp.duration) > 0.01)) { 
fallbackStart = comp.workAreaStart;
fallbackEnd = comp.workAreaStart + comp.workAreaDuration;
}
} catch (eWA) {
}
var firstKey = null;
var lastKey = null;
var anyKeys = false;
var needFallback = false;
for (var i = 0; i < shapeProps.length; i += 1) { 
var p = shapeProps[i];
var nk = 0;
try {
nk = p.numKeys;
} catch (eK) {nk = 0;
}
if (nk > 0) { 
anyKeys = true;
var kf = p.keyTime(1);
var kl = p.keyTime(nk);
if ((firstKey === null) || (kf < firstKey)) { 
firstKey = kf;
}
if ((lastKey === null) || (kl > lastKey)) { 
lastKey = kl;
}
if ((propHasLiveExpression(p)) && ((expressionValueVaries(p, kl, fallbackEnd)) || (expressionValueVaries(p, fallbackStart, kf)))) { 
needFallback = true;
}
}
else {
if ((propHasLiveExpression(p)) && (expressionValueVaries(p, fallbackStart, fallbackEnd))) { 
needFallback = true;
}
}}
if ((!anyKeys) && (!needFallback)) { 
return null;
}
if (needFallback) { 
if ((firstKey === null) || (fallbackStart < firstKey)) { 
firstKey = fallbackStart;
}
if ((lastKey === null) || (fallbackEnd > lastKey)) { 
lastKey = fallbackEnd;
}
}
if ((firstKey === null) || (lastKey === null)) { 
return null;
}
if (lastKey < firstKey) { 
lastKey = firstKey;
}
return {end: lastKey, start: firstKey};
}
function matterAE_getLayerShapeTrack(layerIndex, layerName, source) {
try {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var layer = null;
var idx = parseInt(layerIndex, 10);
if ((idx >= 1) && (idx <= comp.numLayers)) { 
var byIdx = comp.layer(idx);
if ((byIdx) && (byIdx.name === String(layerName))) { 
layer = byIdx;
}
}
if (!layer) { 
for (var li = 1; li <= comp.numLayers; li += 1) { 
if (comp.layer(li).name === String(layerName)) { 
layer = comp.layer(li);
break ;
}}
}
if (!layer) { 
return JSON.stringify({error: "Layer not found: " + layerName + " (index " + layerIndex + ")"});
}
var shapeProps = _maeCollectShapeProps(layer, source);
var win = _maeShapeTrackWindow(shapeProps, comp);
if (!win) { 
return JSON.stringify({error: "No animated shape keyframes found for \'" + layerName + "\'"});
}
var fps = comp.frameRate;
var startTime = win.start;
var totalFrames = Math.ceil((win.end - win.start) * fps);
if (totalFrames < 0) { 
totalFrames = 0;
}
var MAX_FRAMES = 300;
var sampleCount = totalFrames + 1;
var truncated = false;
if (sampleCount > MAX_FRAMES) { 
sampleCount = MAX_FRAMES;
truncated = true;
}
var frames = [];
for (var f = 0; f < sampleCount; f += 1) { 
var t = startTime + (f / fps);
var frameShapes = [];
if (source === "mask") { 
var masks = extractMaskVertices(layer, comp, t);
for (var mi = 0; mi < masks.length; mi += 1) { 
frameShapes.push({closed: masks[mi].closed, type: masks[mi].type, vertices: transformVerticesToCompSpace(masks[mi].vertices, layer, comp, null, t)});}
}
else {
var shapes = extractShapeVertices(layer, comp, t);
for (var si = 0; si < shapes.length; si += 1) { 
frameShapes.push({closed: shapes[si].closed !== undefined ? shapes[si].closed : true, isStrokeExpansion: shapes[si].isStrokeExpansion === true, strokeOnly: shapes[si].strokeOnly === true, strokeOnlyJoin: (shapes[si].strokeOnlyJoin) || (1), strokeOnlyWidth: (shapes[si].strokeOnlyWidth) || (0), type: shapes[si].type, vertices: transformVerticesToCompSpace(shapes[si].vertices, layer, comp, null, t)});}
}
frames.push(frameShapes);}
var payload = {fps: fps, frameCount: frames.length, frames: frames, source: source, startTime: startTime, truncated: truncated};
var tmp = new File(Folder.userData.fsName + "/MatterAE_shapetrack_" + new Date().getTime() + ".json");
tmp.encoding = "UTF-8";
if (!tmp.open("w")) { 
return JSON.stringify({error: "Cannot open temp track file"});
}
tmp.write(JSON.stringify(payload));
tmp.close();
return JSON.stringify({file: tmp.fsName, fps: fps, frameCount: frames.length, source: source, startTime: startTime, truncated: truncated});
} catch (e) {return JSON.stringify({error: "getLayerShapeTrack: " + e.toString()});
}
}
function _maeResolveLayerByIndexName(comp, layerIndex, layerName) {
var layer = null;
var idx = parseInt(layerIndex, 10);
if ((idx >= 1) && (idx <= comp.numLayers)) { 
var byIdx = comp.layer(idx);
if ((byIdx) && (byIdx.name === String(layerName))) { 
layer = byIdx;
}
}
if (!layer) { 
for (var li = 1; li <= comp.numLayers; li += 1) { 
if (comp.layer(li).name === String(layerName)) { 
layer = comp.layer(li);
break ;
}}
}
return layer;
}
function _maeAlphaRestore() {
if (!_maeAlphaRender) { 
return;
}
try {
var comp = app.project.activeItem;
if ((comp) && (comp instanceof CompItem)) { 
var ss = _maeAlphaRender.savedSolo;
for (var i = 1; (i <= comp.numLayers) && (i <= ss.length); i++) { 
try {
comp.layer(i).solo = ss[i - 1];
} catch (eS) {
}}
try {
comp.resolutionFactor = _maeAlphaRender.savedRes;
} catch (eR) {
}
}
} catch (e) {
}
try {
app.endUndoGroup();
} catch (eG) {
}
_maeAlphaRender = null;
}
function matterAE_beginAlphaRender(layerIndex, layerName) {
try {
if (_maeAlphaRender) { 
_maeAlphaRestore();
}
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var layer = _maeResolveLayerByIndexName(comp, layerIndex, layerName);
if (!layer) { 
return JSON.stringify({error: "Layer not found: " + layerName + " (index " + layerIndex + ")"});
}
var fps = comp.frameRate;
var t0 = layer.inPoint;
if (t0 < 0) { 
t0 = 0;
}
var t1 = layer.outPoint;
if (t1 > comp.duration) { 
t1 = comp.duration;
}
if (t1 <= t0) { 
t0 = 0;
t1 = comp.duration;
}
var totalFrames = Math.ceil((t1 - t0) * fps);
if (totalFrames < 0) { 
totalFrames = 0;
}
var MAX_FRAMES = 300;
var count = totalFrames + 1;
var truncated = false;
if (count > MAX_FRAMES) { 
count = MAX_FRAMES;
truncated = true;
}
var maxDim = Math.max(comp.width, comp.height);
var k = Math.round(maxDim / 600);
if (k < 1) { 
k = 1;
}
if (k > 4) { 
k = 4;
}
var dir = new Folder(Folder.userData.fsName + "/MatterAE_alpha_" + new Date().getTime());
if (!dir.exists) { 
dir.create();
}
var frames = [];
for (var f = 0; f < count; f += 1) { 
var t = t0 + (f / fps);
if (t > t1) { 
t = t1;
}
frames.push({frame: f, path: dir.fsName + "/f" + f + ".png", t: t});}
var savedSolo = [];
for (var i = 1; i <= comp.numLayers; i += 1) { 
savedSolo.push(comp.layer(i).solo);}
var savedRes = comp.resolutionFactor;
app.beginUndoGroup("MatterAE: Import Animated Collider");
_maeAlphaRender = {dir: dir.fsName, savedRes: savedRes, savedSolo: savedSolo};
for (var j = 1; j <= comp.numLayers; j += 1) { 
try {
comp.layer(j).solo = comp.layer(j) === layer;
} catch (eSo) {
}}
try {
comp.resolutionFactor = [k, k];
} catch (eRf) {
}
return JSON.stringify({compHeight: comp.height, compWidth: comp.width, dir: dir.fsName, fps: fps, frameCount: count, frames: frames, ok: true, resFactor: k, startTime: t0, truncated: truncated});
} catch (e) {_maeAlphaRestore();
return JSON.stringify({error: "beginAlphaRender: " + e.toString()});
}
}
function matterAE_renderAlphaFrame(t, pngPath) {
try {
if (!_maeAlphaRender) { 
return JSON.stringify({error: "No active alpha render"});
}
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var png = new File(pngPath);
if (png.exists) { 
png.remove();
}
comp.saveFrameToPng(parseFloat(t), png);
var p0 = new Date().getTime();
var lastLen = -1;
var hits = 0;
var ok = false;
while ((new Date().getTime() - p0) < 8000) {
var fp = new File(pngPath);
if (fp.exists) { 
var len = fp.length;
if ((len > 0) && (len === lastLen)) { 
hits++;
if (hits >= 3) { 
ok = true;
break ;
}
}
else {
hits = 0;
}
lastLen = len;
}
$.sleep(15);
}
return JSON.stringify({bytes: new File(pngPath).length, ok: ok, path: pngPath});
} catch (e) {return JSON.stringify({error: "renderAlphaFrame: " + e.toString()});
}
}
function matterAE_endAlphaRender() {
try {
var dir = _maeAlphaRender ? _maeAlphaRender.dir : null;
_maeAlphaRestore();
return JSON.stringify({dir: dir, ok: true});
} catch (e) {_maeAlphaRender = null;
return JSON.stringify({error: "endAlphaRender: " + e.toString()});
}
}
function matterAE_cleanupAlphaFrames(dirPath) {
try {
var dir = new Folder(String(dirPath));
if (dir.exists) { 
var files = dir.getFiles();
for (var i = 0; i < files.length; i += 1) { 
try {
files[i].remove();
} catch (eF) {
}}
try {
dir.remove();
} catch (eD) {
}
}
return JSON.stringify({ok: true});
} catch (e) {return JSON.stringify({error: "cleanupAlphaFrames: " + e.toString()});
}
}
function matterAE_transformTracedShapes(filePath) {
try {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Trace temp file not found: " + filePath});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (eR) {return JSON.stringify({error: "Cannot read trace file: " + eR.message});
}
var payload = JSON.parse(jsonStr);
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var items = (payload) && (payload.items) ? payload.items : [];
var out = [];
for (var i = 0; i < items.length; i += 1) { 
var item = items[i];
var layer = null;
try {
if ((item.index >= 1) && (item.index <= comp.numLayers)) { 
layer = comp.layer(item.index);
}
} catch (eL) {layer = null;
}
if (((!layer) || (layer.name !== item.name)) || (!item.shapes)) { 
out.push({index: item.index, shapes: null});
continue ;
}
var shapesOut = [];
var failed = false;
for (var s = 0; s < item.shapes.length; s += 1) { 
try {
shapesOut.push(transformVerticesToCompSpace(item.shapes[s], layer, comp, item.scale));
} catch (eT) {failed = true;
break ;
}}
out.push({index: item.index, shapes: failed ? null : shapesOut});}
return JSON.stringify({items: out});
} catch (e) {return JSON.stringify({error: "transformTracedShapes: " + e.toString()});
}
}
function _maeFindCompLayerByName(comp, name) {
for (var i = 1; i <= comp.numLayers; i += 1) { 
if (comp.layer(i).name === String(name)) { 
return comp.layer(i);
}}
return null;
}
function _maeUnseparatePosition(posProp) {
if (!posProp) { 
return;
}
try {
if ((posProp.isSeparationLeader === true) && (posProp.dimensionsSeparated === true)) { 
posProp.dimensionsSeparated = false;
}
} catch (eUnsep) {
}
}
function _maeApplyChildTrack(childLayer, track, isUnlocked) {
if (((!track) || (!track.times)) || (track.times.length === 0)) { 
return false;
}
if (track.times.length !== track.positions.length) { 
return false;
}
if (track.times.length !== track.rotations.length) { 
return false;
}
var tg = childLayer.property("ADBE Transform Group");
if (!tg) { 
return false;
}
var pp = tg.property("ADBE Position");
var rp = tg.property("ADBE Rotate Z");
var sp = tg.property("ADBE Scale");
if ((!pp) || (!rp)) { 
return false;
}
_maeUnseparatePosition(pp);
var hasScales = (track.scales) && (track.scales.length === track.times.length);
var oldPos = pp.value;
var oldScaleZ = 100;
if (((hasScales) && (childLayer.threeDLayer)) && (sp)) { 
try {
oldScaleZ = sp.value[2];
} catch (eZ) {oldScaleZ = 100;
}
}
try {
pp.expression = "";
} catch (e1) {
}
try {
rp.expression = "";
} catch (e2) {
}
while (pp.numKeys > 0) {
pp.removeKey(1);
}
while (rp.numKeys > 0) {
rp.removeKey(1);
}
var times = [];
var positions = [];
var rotations = [];
var scaleVals = [];
for (var f = 0; f < track.times.length; f += 1) { 
var keyTime = parseFloat(track.times[f]);
if ((!isUnlocked) && (keyTime > LITE_MAX_DURATION)) { 
break ;
}
times.push(keyTime);
rotations.push(parseFloat(track.rotations[f]));
if (childLayer.threeDLayer) { 
positions.push([parseFloat(track.positions[f][0]), parseFloat(track.positions[f][1]), (oldPos[2]) || (0)]);
}
else {
positions.push([parseFloat(track.positions[f][0]), parseFloat(track.positions[f][1])]);
}
if (hasScales) { 
if (childLayer.threeDLayer) { 
scaleVals.push([parseFloat(track.scales[f][0]), parseFloat(track.scales[f][1]), oldScaleZ]);
}
else {
scaleVals.push([parseFloat(track.scales[f][0]), parseFloat(track.scales[f][1])]);
}
}}
if (times.length === 0) { 
return false;
}
try {
pp.setValuesAtTimes(times, positions);
} catch (ePosChild) {return false;
}
rp.setValuesAtTimes(times, rotations);
for (var k = 1; k <= pp.numKeys; k += 1) { 
pp.setInterpolationTypeAtKey(k, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
for (var k = 1; k <= rp.numKeys; k += 1) { 
rp.setInterpolationTypeAtKey(k, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
if ((hasScales) && (sp)) { 
try {
sp.expression = "";
while (sp.numKeys > 0) {
sp.removeKey(1);
}
sp.setValuesAtTimes(times, scaleVals);
for (var k = 1; k <= sp.numKeys; k += 1) { 
sp.setInterpolationTypeAtKey(k, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
} catch (eS) {
}
}
return true;
}
function _maeFindProjectLayer(compId, layerName, layerIndex, layerId) {
try {
var comp = null;
for (var i = 1; i <= app.project.numItems; i += 1) { 
var it = app.project.item(i);
if ((it instanceof CompItem) && (it.id === compId)) { 
comp = it;
break ;
}}
if (!comp) { 
return null;
}
if (typeof layerId === "number") { 
for (var i = 1; i <= comp.numLayers; i += 1) { 
try {
if (comp.layer(i).id === layerId) { 
return comp.layer(i);
}
} catch (eLi) {
}}
}
var idx = parseInt(layerIndex, 10);
if ((idx >= 1) && (idx <= comp.numLayers)) { 
var byIdx = comp.layer(idx);
if ((byIdx) && (byIdx.name === String(layerName))) { 
return byIdx;
}
}
for (var i = 1; i <= comp.numLayers; i += 1) { 
if (comp.layer(i).name === String(layerName)) { 
return comp.layer(i);
}}
} catch (e) {
}
return null;
}
function _maeCopyLayerIntoComp(srcLayer, comp) {
var found = null;
var countBefore = comp.numLayers;
var useId = false;
try {
useId = (countBefore > 0) && (typeof comp.layer(1).id === "number");
} catch (eId) {useId = false;
}
var before = [];
for (var i = 1; i <= countBefore; i += 1) { 
before.push(useId ? comp.layer(i).id : comp.layer(i));}
try {
srcLayer.copyToComp(comp);
} catch (eCopy) {return null;
}
if (comp.numLayers !== (countBefore + 1)) { 
return null;
}
for (var i = 1; i <= comp.numLayers; i += 1) { 
cand = comp.layer(i);
isOld = false;
for (var j = 0; j < before.length; j += 1) { 
if (useId ? cand.id : cand === before[j]) { 
isOld = true;
break ;
}}
if (!isOld) { 
if (found !== null) { 
return null;
}
found = cand;
}}
return found;
}
function _maeApplySourceSpawn(dup, track, isUnlocked, scaleMult) {
var tg = dup.property("ADBE Transform Group");
if (!tg) { 
return false;
}
try {
var sr = dup.sourceRectAtTime(0, false);
var ap = tg.property("ADBE Anchor Point");
if ((((sr) && (ap)) && (sr.width)) && (sr.height)) { 
if (dup.threeDLayer) { 
ap.setValue([sr.left + (sr.width / 2), sr.top + (sr.height / 2), 0]);
}
else {
ap.setValue([sr.left + (sr.width / 2), sr.top + (sr.height / 2)]);
}
}
} catch (eAnc) {
}
var baseRot = 0;
try {
baseRot = tg.property("ADBE Rotate Z").value;
} catch (eBR) {baseRot = 0;
}
var baseScale = [100, 100];
try {
baseScale = tg.property("ADBE Scale").value;
} catch (eBS) {baseScale = [100, 100];
}
var adj = {positions: track.positions, rotations: [], times: track.times};
for (var i = 0; i < track.rotations.length; i += 1) { 
adj.rotations.push(parseFloat(track.rotations[i]) + baseRot);}
if (!_maeApplyChildTrack(dup, adj, isUnlocked)) { 
return false;
}
try {
var sp = tg.property("ADBE Scale");
var mult = (isFinite(scaleMult)) && (scaleMult > 0) ? scaleMult : 1;
sp.expression = "";
while (sp.numKeys > 0) {
sp.removeKey(1);
}
if (dup.threeDLayer) { 
sp.setValue([baseScale[0] * mult, baseScale[1] * mult, baseScale[2] !== undefined ? baseScale[2] : 100]);
}
else {
sp.setValue([baseScale[0] * mult, baseScale[1] * mult]);
}
} catch (eSc) {
}
return true;
}
function _maeAddShardMask(layer, ring) {
try {
if ((!ring) || (ring.length < 3)) { 
return;
}
var mg = layer.property("ADBE Mask Parade");
if (!mg) { 
return;
}
var hadMasks = false;
try {
hadMasks = mg.numProperties > 0;
} catch (eHm) {
}
var mask = mg.addProperty("ADBE Mask Atom");
var shp = new Shape();
var vts = [];
for (var i = 0; i < ring.length; i += 1) { 
vts.push([parseFloat(ring[i][0]), parseFloat(ring[i][1])]);}
shp.vertices = vts;
shp.inTangents = [];
shp.outTangents = [];
shp.closed = true;
mask.property("ADBE Mask Shape").setValue(shp);
try {
mask.maskMode = hadMasks ? MaskMode.INTERSECT : MaskMode.ADD;
} catch (eMm) {
}
} catch (eMask) {
}
}
function _maeBuildStudioShapeLayer(comp, def) {
var layer = comp.layers.addShape();
try {
layer.name = String(def.id);
} catch (eNm) {
}
var rootVec = layer.property("ADBE Root Vectors Group");
var grp = rootVec.addProperty("ADBE Vector Group");
var contents = grp.property("ADBE Vectors Group");
if (def.parametric) { 
var pm = def.parametric;
if (def.kind === "ellipse") { 
var ell = contents.addProperty("ADBE Vector Shape - Ellipse");
ell.property("ADBE Vector Ellipse Size").setValue([pm.w, pm.h]);
}
else {
var rect = contents.addProperty("ADBE Vector Shape - Rect");
rect.property("ADBE Vector Rect Size").setValue([pm.w, pm.h]);
if ((pm.round) && (pm.round > 0)) { 
try {
rect.property("ADBE Vector Rect Roundness").setValue(pm.round);
} catch (eRnd) {
}
}
}
if (pm.rot) { 
try {
grp.property("ADBE Vector Transform Group").property("ADBE Vector Rotation").setValue(pm.rot);
} catch (eGRot) {
}
}
}
else if (((def.rings) && (def.rings.length)) || ((def.ring) && (def.ring.length >= 3))) {
var ringList = (def.rings) && (def.rings.length) ? def.rings : [def.ring];
var addedPath = false;
for (var rgI = 0; rgI < ringList.length; rgI += 1) { 
var rg = ringList[rgI];
if ((!rg) || (rg.length < 3)) { 
continue ;
}
var pathGrp = contents.addProperty("ADBE Vector Shape - Group");
var shp = new Shape();
var vts = [];
for (var v = 0; v < rg.length; v += 1) { 
vts.push([parseFloat(rg[v][0]), parseFloat(rg[v][1])]);}
shp.vertices = vts;
shp.inTangents = [];
shp.outTangents = [];
shp.closed = true;
pathGrp.property("ADBE Vector Shape").setValue(shp);
addedPath = true;}
if (!addedPath) { 
try {
layer.remove();
} catch (eBadDef2) {
}
return null;
}
}
else {
try {
layer.remove();
} catch (eBadDef) {
}
return null;
}
if ((def.fill !== null) && (def.fill !== false)) { 
var fill = contents.addProperty("ADBE Vector Graphic - Fill");
var col = (def.fill) && (def.fill.length >= 3) ? def.fill : [0.29, 0.62, 1];
fill.property("ADBE Vector Fill Color").setValue([parseFloat(col[0]), parseFloat(col[1]), parseFloat(col[2]), 1]);
}
if ((def.stroke) && (def.stroke.width > 0)) { 
try {
var stk = contents.addProperty("ADBE Vector Graphic - Stroke");
var scol = (def.stroke.color) && (def.stroke.color.length >= 3) ? def.stroke.color : [1, 1, 1];
stk.property("ADBE Vector Stroke Color").setValue([parseFloat(scol[0]), parseFloat(scol[1]), parseFloat(scol[2]), 1]);
stk.property("ADBE Vector Stroke Width").setValue(parseFloat(def.stroke.width));
try {
stk.property("ADBE Vector Stroke Line Cap").setValue(1);
} catch (eSCap) {
}
var jnV = parseInt(def.stroke.join, 10);
if (!((jnV >= 1) && (jnV <= 3))) { 
jnV = 1;
}
try {
stk.property("ADBE Vector Stroke Line Join").setValue(jnV);
} catch (eSJn) {
}
} catch (eStk) {
}
}
return layer;
}
function matterAE_createStudioLayers(filePath) {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Temp file not found: " + filePath});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (eRead) {return JSON.stringify({error: "Cannot read file: " + eRead.message});
}
try {
payload = JSON.parse(jsonStr);
} catch (eJson) {return JSON.stringify({error: "Invalid JSON in file: " + eJson.message});
}
var comp = null;
for (var ci = 1; ci <= app.project.numItems; ci += 1) { 
if ((app.project.item(ci) instanceof CompItem) && (app.project.item(ci).name === String(payload.compName))) { 
comp = app.project.item(ci);
break ;
}}
if (!comp) { 
return JSON.stringify({error: "Baked comp not found: " + String(payload.compName)});
}
var isUnlocked = matterAE_isLicensed();
var duration = comp.duration;
app.beginUndoGroup("MatterAE - Studio shapes");
try {
var madeShapes = 0;
var madeParticles = 0;
var sourceCopyFallbacks = 0;
var defs = (payload.defs) || ([]);
for (var i = 0; i < defs.length; i += 1) { 
var def = defs[i];
if ((!def) || (!def.id)) { 
continue ;
}
var lyr = _maeBuildStudioShapeLayer(comp, def);
if (!lyr) { 
continue ;
}
try {
lyr.inPoint = 0;
lyr.outPoint = duration;
} catch (eSpan) {
}
if (((def.track) && (def.track.times)) && (def.track.times.length > 0)) { 
_maeApplyChildTrack(lyr, def.track, isUnlocked);
}
else {
if ((def.position) && (def.position.length >= 2)) { 
var tgS = lyr.property("ADBE Transform Group");
try {
tgS.property("ADBE Position").setValue([parseFloat(def.position[0]), parseFloat(def.position[1])]);
} catch (ePos) {
}
if (def.rotation) { 
try {
tgS.property("ADBE Rotate Z").setValue(parseFloat(def.rotation));
} catch (eRot) {
}
}
}
}
madeShapes++;}
var PARTICLE_HARD_CAP = 400;
var emitters = (payload.emitters) || ([]);
for (var i = 0; i < emitters.length; i += 1) { 
var em = emitters[i];
if ((((!em) || (!em.spawns)) || (!em.templates)) || (!em.templates.length)) { 
continue ;
}
var tmplCache = {};
var custScale = em.customScale !== undefined ? parseFloat(em.customScale) : 100;
if ((isNaN(custScale)) || (custScale <= 0)) { 
custScale = 100;
}
for (var k = 0; k < em.spawns.length; k += 1) { 
if (madeParticles >= PARTICLE_HARD_CAP) { 
break ;
}
var spEv = em.spawns[k];
if ((!spEv) || (!spEv.track)) { 
continue ;
}
var spT = parseFloat(spEv.spawnTime);
if ((isNaN(spT)) || (spT < 0)) { 
continue ;
}
if ((!isUnlocked) && (spT > LITE_MAX_DURATION)) { 
continue ;
}
var kindIdx = (parseInt(spEv.kindIdx, 10)) || (0);
var colorIdx = (parseInt(spEv.colorIdx, 10)) || (0);
if (kindIdx >= em.templates.length) { 
kindIdx = 0;
}
var cols = (em.colors) || ([]);
var fillCol = colorIdx < cols.length ? cols[colorIdx] : null;
var src = (em.templateSources) && (kindIdx < em.templateSources.length) ? em.templateSources[kindIdx] : null;
var cacheKey = src ? "src_" + kindIdx : kindIdx + "_" + colorIdx;
var cache = tmplCache[cacheKey];
if (!cache) { 
var tmpl = null;
var fromSource = false;
if (src) { 
var srcLayer = _maeFindProjectLayer(src.compId, src.name, src.index, src.layerId);
if (srcLayer) { 
tmpl = _maeCopyLayerIntoComp(srcLayer, comp);
fromSource = tmpl !== null;
if (tmpl) { 
try {
tmpl.name = String(em.id) + " template " + cacheKey;
} catch (eTn) {
}
}
else {
sourceCopyFallbacks++;
}
}
}
if (!tmpl) { 
tmpl = _maeBuildStudioShapeLayer(comp, {fill: fillCol, id: String(em.id) + " template " + cacheKey, kind: "particle", ring: em.templates[kindIdx], stroke: (em.stroke) || (null)});
fromSource = false;
}
if (!tmpl) { 
continue ;
}
try {
tmpl.enabled = false;
} catch (eTmplOff) {
}
cache = {isSource: fromSource, layer: tmpl};
tmplCache[cacheKey] = cache;
}
var dup = null;
try {
dup = cache.layer.duplicate();
} catch (eDupP) {dup = null;
}
if (!dup) { 
continue ;
}
try {
dup.enabled = true;
} catch (eDupOn) {
}
try {
dup.name = String((spEv.childId) || (String(em.id) + " x" + k + 1));
} catch (eDupNm) {
}
var fac = parseFloat(spEv.factor);
if (cache.isSource) { 
var mult = (custScale / 100) * (!isNaN(fac)) && (fac > 0) ? fac : 1;
_maeApplySourceSpawn(dup, spEv.track, isUnlocked, mult);
}
else {
_maeApplyChildTrack(dup, spEv.track, isUnlocked);
var hasScaleKeys = (spEv.track.scales) && (spEv.track.scales.length > 0);
if ((((!hasScaleKeys) && (!isNaN(fac))) && (fac > 0)) && ((fac < 0.999) || (fac > 1.001))) { 
try {
dup.property("ADBE Transform Group").property("ADBE Scale").setValue([100 * fac, 100 * fac]);
} catch (eFac) {
}
}
}
try {
dup.outPoint = duration;
} catch (eDupOut) {
}
try {
dup.inPoint = spT;
} catch (eDupIn) {
}
madeParticles++;}}
var extra = (payload.spawns) || ([]);
for (var i = 0; i < extra.length; i += 1) { 
if (madeParticles >= PARTICLE_HARD_CAP) { 
break ;
}
var xEv = extra[i];
if (((!xEv) || (!xEv.parentId)) || (!xEv.track)) { 
continue ;
}
var xT = parseFloat(xEv.spawnTime);
if ((isNaN(xT)) || (xT < 0)) { 
continue ;
}
if ((!isUnlocked) && (xT > LITE_MAX_DURATION)) { 
continue ;
}
var xParent = _maeFindCompLayerByName(comp, xEv.parentId);
if (!xParent) { 
continue ;
}
var xChild = null;
try {
xChild = xParent.duplicate();
} catch (eXd) {xChild = null;
}
if (!xChild) { 
continue ;
}
try {
xChild.name = String((xEv.childId) || (String(xEv.parentId) + " x" + i + 1));
} catch (eXn) {
}
_maeApplyChildTrack(xChild, xEv.track, isUnlocked);
if (xEv.maskRing) { 
_maeAddShardMask(xChild, xEv.maskRing);
}
try {
xChild.outPoint = duration;
} catch (eXo) {
}
try {
xChild.inPoint = xT;
} catch (eXi) {
}
madeParticles++;}
var deaths = (payload.deaths) || ([]);
for (var i = 0; i < deaths.length; i += 1) { 
var dEv = deaths[i];
if ((!dEv) || (!dEv.layerId)) { 
continue ;
}
var dT = parseFloat(dEv.time);
if ((isNaN(dT)) || (dT < 0)) { 
continue ;
}
if ((!isUnlocked) && (dT > LITE_MAX_DURATION)) { 
continue ;
}
var dying = _maeFindCompLayerByName(comp, dEv.layerId);
if (dying) { 
try {
dying.outPoint = dT;
} catch (eDie) {
}
}}
app.endUndoGroup();
var studioResult = {particleLayers: madeParticles, shapeLayers: madeShapes, success: true};
if (sourceCopyFallbacks > 0) { 
studioResult.sourceCopyFallbacks = sourceCopyFallbacks;
}
return JSON.stringify(studioResult);
} catch (eStudio) {app.endUndoGroup();
return JSON.stringify({error: "Studio bake crashed at line " + eStudio.line + ": " + eStudio.message});
}
}
function applyBakedDataToNewComp(filePath) {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Temp file not found: " + filePath});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (e) {return JSON.stringify({error: "Cannot read file: " + e.message});
}
try {
payload = JSON.parse(jsonStr);
} catch (e) {return JSON.stringify({error: "Invalid JSON in file: " + e.message});
}
var bakedData = payload.baked;
var duration = parseFloat(payload.duration);
var staticLayers = (payload.staticLayers) || ([]);
var idByIndex = (payload.idByIndex) || ({});
if ((isNaN(duration)) || (duration <= 0)) { 
return JSON.stringify({error: "Invalid duration: " + String(payload.duration)});
}
var isUnlocked = matterAE_isLicensed();
if ((!isUnlocked) && (duration > LITE_MAX_DURATION)) { 
duration = LITE_MAX_DURATION;
}
var studioOnly = payload.studioOnly === true;
var sourceComp = null;
if (payload.compId) { 
for (var ci = 1; ci <= app.project.numItems; ci += 1) { 
if ((app.project.item(ci) instanceof CompItem) && (app.project.item(ci).id === payload.compId)) { 
sourceComp = app.project.item(ci);
break ;
}}
}
if (!sourceComp) { 
sourceComp = app.project.activeItem;
}
if ((!sourceComp) || (!(sourceComp instanceof CompItem))) { 
sourceComp = null;
}
if ((!sourceComp) && (!studioOnly)) { 
return JSON.stringify({error: "Original composition not found!"});
}
app.beginUndoGroup("MatterAE - Bake to New Comp");
try {
if (studioOnly) { 
var scW = parseInt(payload.compWidth, 10);
var scH = parseInt(payload.compHeight, 10);
var scFps = parseFloat(payload.compFps);
if ((isNaN(scW)) || (scW < 4)) { 
scW = sourceComp ? sourceComp.width : 1920;
}
if ((isNaN(scH)) || (scH < 4)) { 
scH = sourceComp ? sourceComp.height : 1080;
}
if ((isNaN(scFps)) || (scFps <= 0)) { 
scFps = sourceComp ? sourceComp.frameRate : 30;
}
var scPar = sourceComp ? sourceComp.pixelAspect : 1;
var baseNm = "MatterAE project";
if (payload.bakeName) { 
baseNm = String(payload.bakeName) + "_MatterAE";
}
var nb = 1;
newCompName = baseNm + " " + nb;
var takenNm = true;
while (takenNm) {
takenNm = false;
for (var un = 1; un <= app.project.numItems; un += 1) { 
if ((app.project.item(un) instanceof CompItem) && (app.project.item(un).name === newCompName)) { 
takenNm = true;
nb++;
newCompName = baseNm + " " + nb;
break ;
}}
}
newComp = app.project.items.addComp(newCompName, scW, scH, scPar, duration, scFps);
}
else {
newComp = sourceComp.duplicate();
newCompName = sourceComp.name + "_MatterAE";
var counter = 2;
var nameExists = true;
while (nameExists) {
nameExists = false;
for (var i = 1; i <= app.project.numItems; i += 1) { 
if ((app.project.item(i) instanceof CompItem) && (app.project.item(i).name === newCompName)) { 
nameExists = true;
newCompName = sourceComp.name + "_MatterAE " + counter;
counter++;
break ;
}}
}
newComp.name = newCompName;
}
newComp.duration = duration;
var appliedCount = 0;
var skippedLayers = 0;
if ((payload.pruneToImported === true) && (!studioOnly)) { 
var keepFlags = [];
for (var pl = 1; pl <= newComp.numLayers; pl += 1) { 
var pMapped = idByIndex[newComp.layer(pl).index];
if (pMapped) { 
try {
newComp.layer(pl).name = pMapped;
} catch (ePrN) {
}
keepFlags[pl] = true;
}
else {
keepFlags[pl] = false;
}}
for (pl = newComp.numLayers; pl >= 1; pl--) { 
if (!keepFlags[pl]) { 
try {
newComp.layer(pl).locked = false;
} catch (ePrL) {
}
try {
newComp.layer(pl).remove();
} catch (ePrR) {
}
}}
idByIndex = {};
}
for (var l = 1; l <= newComp.numLayers; l += 1) { 
var newLayer = newComp.layer(l);
var mappedId = idByIndex[newLayer.index];
if (mappedId) { 
try {
newLayer.name = mappedId;
} catch (eRename) {
}
}
var layerName = newLayer.name;
try {
if (newLayer.canSetTimeRemapEnabled) { 
newLayer.timeRemapEnabled = true;
}
newLayer.inPoint = 0;
newLayer.outPoint = duration;
} catch (e) {
}
if (!bakedData[layerName]) { 
continue ;
}
if (!bakedData[layerName]) { 
continue ;
}
var isStatic = false;
for (var sl = 0; sl < staticLayers.length; sl += 1) { 
if (staticLayers[sl] === layerName) { 
isStatic = true;
break ;
}}
if (isStatic) { 
continue ;
}
var transformGroup = newLayer.property("ADBE Transform Group");
if (!transformGroup) { 
continue ;
}
var anchorProp = transformGroup.property("ADBE Anchor Point");
var posProp = transformGroup.property("ADBE Position");
var scaleProp = transformGroup.property("ADBE Scale");
var rotProp = transformGroup.property("ADBE Rotate Z");
if ((((!anchorProp) || (!posProp)) || (!scaleProp)) || (!rotProp)) { 
continue ;
}
_maeUnseparatePosition(posProp);
try {
posProp.expression = "";
} catch (eSepPos) {skippedLayers++;
continue ;
}
rotProp.expression = "";
while (posProp.numKeys > 0) {
posProp.removeKey(1);
}
while (rotProp.numKeys > 0) {
rotProp.removeKey(1);
}
var oldPos = posProp.value;
var d = bakedData[layerName];
if ((((d.times) && (d.times.length > 0)) && (d.times.length === d.positions.length)) && (d.times.length === d.rotations.length)) { 
var times = [];
var positions = [];
var rotations = [];
var hasScales = (d.scales) && (d.scales.length === d.times.length);
var scaleVals = [];
var oldScaleZ = 100;
if ((hasScales) && (newLayer.threeDLayer)) { 
try {
oldScaleZ = scaleProp.value[2];
} catch (eOZ) {oldScaleZ = 100;
}
}
for (var f = 0; f < d.times.length; f += 1) { 
var keyTime = parseFloat(d.times[f]);
if ((!isUnlocked) && (keyTime > LITE_MAX_DURATION)) { 
break ;
}
times.push(keyTime);
rotations.push(parseFloat(d.rotations[f]));
if (newLayer.threeDLayer) { 
positions.push([parseFloat(d.positions[f][0]), parseFloat(d.positions[f][1]), (oldPos[2]) || (0)]);
}
else {
positions.push([parseFloat(d.positions[f][0]), parseFloat(d.positions[f][1])]);
}
if (hasScales) { 
if (newLayer.threeDLayer) { 
scaleVals.push([parseFloat(d.scales[f][0]), parseFloat(d.scales[f][1]), oldScaleZ]);
}
else {
scaleVals.push([parseFloat(d.scales[f][0]), parseFloat(d.scales[f][1])]);
}
}}
if (times.length > 0) { 
posProp.setValuesAtTimes(times, positions);
rotProp.setValuesAtTimes(times, rotations);
if (hasScales) { 
try {
scaleProp.expression = "";
while (scaleProp.numKeys > 0) {
scaleProp.removeKey(1);
}
scaleProp.setValuesAtTimes(times, scaleVals);
for (var ksc = 1; ksc <= scaleProp.numKeys; ksc += 1) { 
scaleProp.setInterpolationTypeAtKey(ksc, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
} catch (eScW) {
}
}
}
for (var k = 1; k <= posProp.numKeys; k += 1) { 
posProp.setInterpolationTypeAtKey(k, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
for (var kr = 1; kr <= rotProp.numKeys; kr += 1) { 
rotProp.setInterpolationTypeAtKey(kr, KeyframeInterpolationType.LINEAR, KeyframeInterpolationType.LINEAR);}
appliedCount++;
}}
var deaths = (payload.deaths) || ([]);
for (var dIdx = 0; dIdx < deaths.length; dIdx += 1) { 
var dEv = deaths[dIdx];
if ((!dEv) || (!dEv.layerId)) { 
continue ;
}
var dT = parseFloat(dEv.time);
if ((isNaN(dT)) || (dT < 0)) { 
continue ;
}
if ((!isUnlocked) && (dT > LITE_MAX_DURATION)) { 
continue ;
}
var dyingLayer = _maeFindCompLayerByName(newComp, dEv.layerId);
if (dyingLayer) { 
try {
dyingLayer.outPoint = dT;
} catch (eOut) {
}
}}
var births = (payload.births) || ([]);
for (var biIdx = 0; biIdx < births.length; biIdx += 1) { 
var biEv = births[biIdx];
if ((!biEv) || (!biEv.layerId)) { 
continue ;
}
var biT = parseFloat(biEv.time);
if ((isNaN(biT)) || (biT <= 0)) { 
continue ;
}
if ((!isUnlocked) && (biT > LITE_MAX_DURATION)) { 
continue ;
}
var bornLayer = _maeFindCompLayerByName(newComp, biEv.layerId);
if (bornLayer) { 
try {
if (bornLayer.outPoint > biT) { 
bornLayer.inPoint = biT;
}
} catch (eIn) {
}
}}
var spawns = (payload.spawns) || ([]);
var spawnsMade = 0;
var SPAWN_HARD_CAP = 400;
for (var sIdx = 0; sIdx < spawns.length; sIdx += 1) { 
if (spawnsMade >= SPAWN_HARD_CAP) { 
break ;
}
var sEv = spawns[sIdx];
if (((!sEv) || (!sEv.parentId)) || (!sEv.track)) { 
continue ;
}
var sT = parseFloat(sEv.spawnTime);
if ((isNaN(sT)) || (sT < 0)) { 
continue ;
}
if ((!isUnlocked) && (sT > LITE_MAX_DURATION)) { 
continue ;
}
var parentLayer = _maeFindCompLayerByName(newComp, sEv.parentId);
if (!parentLayer) { 
continue ;
}
var childLayer = null;
try {
childLayer = parentLayer.duplicate();
} catch (eDupC) {childLayer = null;
}
if (!childLayer) { 
continue ;
}
try {
childLayer.name = String((sEv.childId) || (String(sEv.parentId) + " x" + sIdx + 1));
} catch (eNmC) {
}
_maeApplyChildTrack(childLayer, sEv.track, isUnlocked);
if (sEv.maskRing) { 
_maeAddShardMask(childLayer, sEv.maskRing);
}
try {
childLayer.outPoint = duration;
} catch (eOutC) {
}
try {
childLayer.inPoint = sT;
} catch (eIn) {
}
spawnsMade++;}
newComp.openInViewer();
app.endUndoGroup();
var bakeResult = {childLayers: spawnsMade, compName: newCompName, layersProcessed: appliedCount, success: true};
if (skippedLayers > 0) { 
bakeResult.skipped = skippedLayers;
}
return JSON.stringify(bakeResult);
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Bake crashed at line " + e.line + ": " + e.message});
}
}
function matterAE_applyCollisionMarkers(filePath) {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Temp file not found: " + filePath});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (e) {return JSON.stringify({error: "Cannot read file: " + e.message});
}
try {
payload = JSON.parse(jsonStr);
} catch (e) {return JSON.stringify({error: "Invalid JSON in file: " + e.message});
}
var markers = (payload.markers) || ([]);
var fps = parseFloat(payload.fps);
if ((isNaN(fps)) || (fps <= 0)) { 
return JSON.stringify({error: "Invalid fps: " + String(payload.fps)});
}
var comp = null;
for (var i = 1; i <= app.project.numItems; i += 1) { 
if ((app.project.item(i) instanceof CompItem) && (app.project.item(i).name === payload.compName)) { 
comp = app.project.item(i);
break ;
}}
if (!comp) { 
return JSON.stringify({error: "Comp \'" + String(payload.compName) + "\' not found"});
}
app.beginUndoGroup("MatterAE - Collision Markers");
var added = 0;
try {
var markerProp = comp.markerProperty;
var usedFrames = {};
for (var m = 0; m < markers.length; m += 1) { 
var frame = parseInt(markers[m].frame, 10);
if ((isNaN(frame)) || (frame < 0)) { 
continue ;
}
var key = String(frame);
if (usedFrames[key]) { 
continue ;
}
usedFrames[key] = true;
var t = frame / fps;
if (t > comp.duration) { 
continue ;
}
var mv = new MarkerValue("Hit: " + String(markers[m].bodyAId) + " x " + String(markers[m].bodyBId));
markerProp.setValueAtTime(t, mv);
added++;}
app.endUndoGroup();
return JSON.stringify({markerCount: added, success: true});
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Markers failed: " + e.message});
}
}
function _mAE_num(n) {
var v = Number(n);
if ((isNaN(v)) || (!isFinite(v))) { 
return "0";
}
return String(v);
}
function _mAE_str(s) {
var t = String(s);
var out = "";
for (var i = 0; i < t.length; i += 1) { 
var ch = t.charAt(i);
if (ch === "\\") { 
out += "\\\\";
}
else if (ch === "\"") {
out += "\\\"";
}
else if (ch === "\n") {
out += "\\n";
}
else if (ch === "\r") {
out += "\\r";
}
else {
out += ch;
}}
return "\"" + out + "\"";
}
function _mAE_color(kind) {
if (kind === "spring") { 
return [1, 0.917, 0];
}
if (kind === "rigid") { 
return [0.659, 1, 0];
}
if (kind === "rope") { 
return [0.835, 0, 0.976];
}
if (kind === "hinge") { 
return [1, 0.251, 0.506];
}
return [1, 1, 1];
}
function _mAE_zeroTransform(layer) {
var tg = layer.property("ADBE Transform Group");
try {
tg.property("ADBE Anchor Point").setValue([0, 0]);
} catch (e1) {
}
try {
tg.property("ADBE Position").setValue([0, 0]);
} catch (e2) {
}
try {
tg.property("ADBE Scale").setValue([100, 100]);
} catch (e3) {
}
try {
tg.property("ADBE Rotate Z").setValue(0);
} catch (e4) {
}
}
function _mAE_newShape(comp, name, label) {
var L = comp.layers.addShape();
L.name = name;
_mAE_zeroTransform(L);
try {
L.shy = true;
} catch (es) {
}
try {
L.label = label;
} catch (el) {
}
return L;
}
function _mAE_uniqueBase(used, base) {
var b = base;
var k = 2;
while (used[b]) {
b = base + "_" + k;
k++;
}
used[b] = true;
return b;
}
function _mAE_addNull(comp, name, posExpr, label) {
var nl = comp.layers.addNull(comp.duration);
nl.name = name;
var tg = nl.property("ADBE Transform Group");
try {
tg.property("ADBE Anchor Point").setValue([0, 0]);
} catch (e1) {
}
try {
tg.property("ADBE Scale").setValue([100, 100]);
} catch (e2) {
}
try {
tg.property("ADBE Rotate Z").setValue(0);
} catch (e3) {
}
tg.property("ADBE Position").expression = posExpr;
try {
nl.shy = true;
} catch (es) {
}
try {
nl.guideLayer = true;
} catch (eg) {
}
try {
nl.label = label;
} catch (el) {
}
return nl;
}
function _mAE_nullExpr(layerName, off) {
return _mAE_EH + "_mp(" + _mAE_str(layerName) + "," + _mAE_num(off[0]) + "," + _mAE_num(off[1]) + ");";
}
function _mAE_fixedExpr(pt) {
return "[" + _mAE_num(pt[0]) + "," + _mAE_num(pt[1]) + "];";
}
function _mAE_addConstraintsNull(comp) {
var nl = comp.layers.addNull(comp.duration);
nl.name = "MatterAE_Constraints";
var tg = nl.property("ADBE Transform Group");
try {
tg.property("ADBE Anchor Point").setValue([0, 0]);
} catch (e1) {
}
try {
tg.property("ADBE Position").setValue([0, 0]);
} catch (e2) {
}
try {
tg.property("ADBE Scale").setValue([100, 100]);
} catch (e3) {
}
try {
tg.property("ADBE Rotate Z").setValue(0);
} catch (e4) {
}
try {
nl.shy = true;
} catch (es) {
}
try {
nl.guideLayer = true;
} catch (eg) {
}
try {
nl.label = 9;
} catch (el) {
}
return nl;
}
function _mAE_addConstraintPoint(dbNull, name, posExpr) {
var fx = dbNull.property("ADBE Effect Parade");
var pc = fx.addProperty("ADBE Point Control");
try {
pc.name = name;
} catch (en) {
}
pc.property(1).expression = posExpr;
return name;
}
function _mAE_addBakedConstraintPoint(dbNull, name, times, values, maxT) {
var fx = dbNull.property("ADBE Effect Parade");
var pc = fx.addProperty("ADBE Point Control");
try {
pc.name = name;
} catch (en) {
}
var pp = pc.property(1);
var ft = [];
var fv = [];
for (var i = 0; i < times.length; i += 1) { 
if (times[i] > (maxT + 1e-04)) { 
continue ;
}
ft.push(times[i]);
fv.push([values[i][0], values[i][1]]);}
if (ft.length > 1) { 
pp.setValuesAtTimes(ft, fv);
}
else {
if (ft.length === 1) { 
pp.setValue([fv[0][0], fv[0][1]]);
}
}
return name;
}
function _mAE_buildLine(comp, name, color, label, width) {
var L = _mAE_newShape(comp, name, label);
var contents = L.property("ADBE Root Vectors Group");
var pg = contents.addProperty("ADBE Vector Shape - Group");
var shp = new Shape();
shp.vertices = [[0, 0], [100, 0]];
shp.inTangents = [[0, 0], [0, 0]];
shp.outTangents = [[0, 0], [0, 0]];
shp.closed = false;
pg.property("ADBE Vector Shape").setValue(shp);
var stroke = contents.addProperty("ADBE Vector Graphic - Stroke");
stroke.property("ADBE Vector Stroke Color").setValue([color[0], color[1], color[2], 1]);
stroke.property("ADBE Vector Stroke Width").setValue((width !== undefined) && (width !== null) ? width : 3);
try {
stroke.property("ADBE Vector Stroke Line Cap").setValue(2);
} catch (ec) {
}
return L;
}
function _mAE_setPathExpr(layer, expr) {
var contents = layer.property("ADBE Root Vectors Group");
var pg = contents.property(1);
pg.property("ADBE Vector Shape").expression = expr;
}
function _mAE_addJointLayer(comp, name, pivotName, color, label) {
var L = _mAE_newShape(comp, name, label);
L.property("ADBE Transform Group").property("ADBE Position").expression = "var dbLayer=thisComp.layer(\"MatterAE_Constraints\");dbLayer.toComp(dbLayer.effect(" + _mAE_str(pivotName) + ")(1));";
var contents = L.property("ADBE Root Vectors Group");
var ell = contents.addProperty("ADBE Vector Shape - Ellipse");
try {
ell.property("ADBE Vector Ellipse Size").setValue([14, 14]);
} catch (ee) {
}
var fill = contents.addProperty("ADBE Vector Graphic - Fill");
fill.property("ADBE Vector Fill Color").setValue([color[0], color[1], color[2], 1]);
return L;
}
function _mAE_rigidPathExpr(endName, startName) {
var qe = _mAE_str(endName);
var qs = _mAE_str(startName);
var e = "";
e += "var dbLayer = thisComp.layer(\"MatterAE_Constraints\");\n";
e += "var MAEConstraintPoints = [\n";
e += "dbLayer.toComp(dbLayer.effect(" + qe + ")(1)),\n";
e += "dbLayer.toComp(dbLayer.effect(" + qs + ")(1))\n";
e += "];\n";
e += "createPath(MAEConstraintPoints, [], [], false);";
return e;
}
function _mAE_springPathExpr(endName, startName, rest) {
var qe = _mAE_str(endName);
var qs = _mAE_str(startName);
var restVal = (rest) && (Number(rest) > 0) ? rest : 500;
var e = "";
e += "var MAEConstraintLength = " + _mAE_num(restVal) + ";\n";
e += "var enable = 1; try { enable = Math.round(effect(\"Enable Coiled Spring\")(1)); } catch(err) { enable = 1; }\n";
e += "var dbLayer = thisComp.layer(\"MatterAE_Constraints\");\n";
e += "var p1 = dbLayer.toComp(dbLayer.effect(" + qe + ")(1));\n";
e += "var p2 = dbLayer.toComp(dbLayer.effect(" + qs + ")(1));\n";
e += "if (enable != 1) {\n";
e += "    createPath([p1, p2], [], [], false);\n";
e += "} else {\n";
e += "    var coils = 18; try { coils = effect(\"Coils\")(1); } catch(err) { coils = 18; }\n";
e += "    var amplitude = 20; try { amplitude = effect(\"Spring Width\")(1); } catch(err) { amplitude = 20; }\n";
e += "    var overlap = 20; try { overlap = effect(\"Spring Depth\")(1); } catch(err) { overlap = 20; }\n";
e += "    var resolution = 200; try { resolution = Math.max(1, Math.round(effect(\"Resolution\")(1))); } catch(err) { resolution = 200; }\n";
e += "    var straightStart = 0.15;\n";
e += "    var straightEnd = 0.85;\n";
e += "    var transition = 0.05;\n";
e += "    var pts = [];\n";
e += "    var vec = sub(p2, p1);\n";
e += "    var dist = length(p1, p2);\n";
e += "    if (dist < 0.001) {\n";
e += "        pts = [p1, p2];\n";
e += "    } else {\n";
e += "        var dir = normalize(vec);\n";
e += "        var perp = [-dir[1], dir[0]];\n";
e += "        var stretchFactor = MAEConstraintLength / Math.max(dist, 1);\n";
e += "        stretchFactor = clamp(stretchFactor, 0.5, 1.2);\n";
e += "        var currentAmp = amplitude * stretchFactor;\n";
e += "        var currentOverlap = overlap * stretchFactor;\n";
e += "        for (var i = 0; i <= resolution; i++) {\n";
e += "            var t = i / resolution;\n";
e += "            var envelope = 0;\n";
e += "            if (t < straightStart) {\n";
e += "                envelope = 0;\n";
e += "            } else if (t < straightStart + transition) {\n";
e += "                envelope = ease(t, straightStart, straightStart + transition, 0, 1);\n";
e += "            } else if (t < straightEnd - transition) {\n";
e += "                envelope = 1;\n";
e += "            } else if (t < straightEnd) {\n";
e += "                envelope = ease(t, straightEnd - transition, straightEnd, 1, 0);\n";
e += "            } else {\n";
e += "                envelope = 0;\n";
e += "            }\n";
e += "            var basePos = add(p1, mul(vec, t));\n";
e += "            var waveY = Math.sin(t * coils * Math.PI * 2) * currentAmp * envelope;\n";
e += "            var waveX = Math.cos(t * coils * Math.PI * 2) * currentOverlap * envelope;\n";
e += "            var offsetPerp = mul(perp, waveY);\n";
e += "            var offsetDir = mul(dir, waveX);\n";
e += "            pts.push(add(basePos, add(offsetPerp, offsetDir)));\n";
e += "        }\n";
e += "    }\n";
e += "    createPath(pts, [], [], false);\n";
e += "}";
return e;
}
function _mAE_sagPathExpr(nameA, nameB, rest) {
var e = _mAE_DBRES;
e += "var mAE_anchorNulls=[" + _mAE_str(nameA) + "," + _mAE_str(nameB) + "];";
e += "var A=eP(mAE_anchorNulls[0]),B=eP(mAE_anchorNulls[1]);if(A==null)A=[0,0];if(B==null)B=[0,0];";
e += "var rest=" + _mAE_num(rest) + ";";
e += "var d=B-A;var dist=length(d);var slack=Math.max(0,rest-dist);var sag=slack*0.6;";
e += "var n=16;var pts=[];for(var i=0;i<=n;i++){var t=i/n;var bp=A+d*t;var para=4*sag*t*(1-t);pts.push(bp+[0,para]);}createPath(pts,[],[],false);";
return e;
}
function _mAE_chainPathExpr(names) {
var namesLit = "[";
for (var i = 0; i < names.length; i += 1) { 
if (i > 0) { 
namesLit += ",";
}
namesLit += _mAE_str(names[i]);}
namesLit += "]";
var e = _mAE_DBRES;
e += "var mAE_anchorNulls=" + namesLit + ";";
e += "var P=[];for(var i=0;i<mAE_anchorNulls.length;i++){var q=eP(mAE_anchorNulls[i]);if(q==null)q=[0,0];P.push(q);}";
e += "var inT=[],outT=[];var k=0.166;";
e += "for(var j=0;j<P.length;j++){var pv=(j>0)?P[j-1]:P[j];var nx=(j<P.length-1)?P[j+1]:P[j];var tn=(nx-pv)*k;outT.push(tn);inT.push([-tn[0],-tn[1]]);}";
e += "createPath(P,inT,outT,false);";
return e;
}
function matterAE_renderConstraints(filePath) {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Temp file not found: " + filePath});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (e) {return JSON.stringify({error: "Cannot read file: " + e.message});
}
try {
payload = JSON.parse(jsonStr);
} catch (e2) {return JSON.stringify({error: "Invalid JSON in file: " + e2.message});
}
var data = payload.data;
if (!data) { 
return JSON.stringify({error: "No constraint data in payload"});
}
var engineChanged = false;
try {
if (app.project.expressionEngine !== "javascript-1.0") { 
app.project.expressionEngine = "javascript-1.0";
engineChanged = true;
}
} catch (eng) {
}
var comp = null;
for (var i = 1; i <= app.project.numItems; i += 1) { 
if ((app.project.item(i) instanceof CompItem) && (app.project.item(i).name === payload.compName)) { 
comp = app.project.item(i);
break ;
}}
if (!comp) { 
return JSON.stringify({error: "Comp \'" + String(payload.compName) + "\' not found"});
}
app.beginUndoGroup("MatterAE - Render Constraints");
var made = 0;
try {
for (var l = comp.numLayers; l >= 1; l--) { 
var lyr = comp.layer(l);
var lnm = (lyr.name) || ("");
if ((lnm.indexOf("MatterAE_") === 0) || (lnm.indexOf("_MatterAE_") === 0)) { 
try {
lyr.locked = false;
} catch (eu) {
}
lyr.remove();
}}
var rigids = (data.rigids) || ([]);
var sags = (data.sags) || ([]);
var chains = (data.chains) || ([]);
var hinges = (data.hinges) || ([]);
var springs = (data.springs) || ([]);
var ropes = (data.ropes) || ([]);
var used = {};
var totalItems = rigids.length + sags.length + chains.length + hinges.length + springs.length + ropes.length;
var dbNull = totalItems > 0 ? _mAE_addConstraintsNull(comp) : null;
for (var n = 0; n < rigids.length; n += 1) { 
base = _mAE_uniqueBase(used, "Rigid_" + rigids[n].a + "-" + rigids[n].b);
eStart = base + "_Start";
eEnd = base + "_End";
_mAE_addConstraintPoint(dbNull, eStart, _mAE_nullExpr(rigids[n].a, rigids[n].aOff));
if (rigids[n].bFixed) { 
_mAE_addConstraintPoint(dbNull, eEnd, _mAE_fixedExpr(rigids[n].bFixed));
}
else {
_mAE_addConstraintPoint(dbNull, eEnd, _mAE_nullExpr(rigids[n].b, rigids[n].bOff));
}
lyrLine = _mAE_buildLine(comp, "MatterAE_" + base, _mAE_color("rigid"), 9);
_mAE_setPathExpr(lyrLine, _mAE_rigidPathExpr(eEnd, eStart));
made++;}
for (var n = 0; n < sags.length; n += 1) { 
base = _mAE_uniqueBase(used, "Rope_" + sags[n].a + "-" + sags[n].b);
eStart = base + "_Start";
eEnd = base + "_End";
_mAE_addConstraintPoint(dbNull, eStart, _mAE_nullExpr(sags[n].a, sags[n].aOff));
_mAE_addConstraintPoint(dbNull, eEnd, _mAE_nullExpr(sags[n].b, sags[n].bOff));
lyrLine = _mAE_buildLine(comp, "MatterAE_" + base, _mAE_color("rope"), 10);
_mAE_setPathExpr(lyrLine, _mAE_sagPathExpr(eStart, eEnd, sags[n].rest));
made++;}
for (var n = 0; n < chains.length; n += 1) { 
base = _mAE_uniqueBase(used, "Chain_" + chains[n].names[0] + "-" + chains[n].names[chains[n].names.length - 1]);
ptNames = [];
for (var k = 0; k < chains[n].names.length; k += 1) { 
enm = base + "_" + k;
_mAE_addConstraintPoint(dbNull, enm, _mAE_nullExpr(chains[n].names[k], chains[n].offs[k]));
ptNames.push(enm);}
lyrLine = _mAE_buildLine(comp, "MatterAE_" + base, _mAE_color("rope"), 10);
_mAE_setPathExpr(lyrLine, _mAE_chainPathExpr(ptNames));
made++;}
for (var n = 0; n < ropes.length; n += 1) { 
base = _mAE_uniqueBase(used, "Rope_" + ropes[n].a + "-" + ropes[n].b);
ptNames = [];
var rnodes = (ropes[n].nodes) || ([]);
var rtimes = (ropes[n].times) || ([]);
for (var k = 0; k < rnodes.length; k += 1) { 
enm = base + "_" + k;
_mAE_addBakedConstraintPoint(dbNull, enm, rtimes, rnodes[k], comp.duration);
ptNames.push(enm);}
lyrLine = _mAE_buildLine(comp, "MatterAE_" + base, _mAE_color("rope"), 10, ropes[n].width);
_mAE_setPathExpr(lyrLine, _mAE_chainPathExpr(ptNames));
made++;}
for (var n = 0; n < hinges.length; n += 1) { 
base = _mAE_uniqueBase(used, "Joint_" + hinges[n].a);
enm = base + "_Pivot";
_mAE_addConstraintPoint(dbNull, enm, _mAE_nullExpr(hinges[n].a, hinges[n].off));
_mAE_addJointLayer(comp, "MatterAE_" + base, enm, _mAE_color("hinge"), 12);
made++;}
for (var n = 0; n < springs.length; n += 1) { 
base = _mAE_uniqueBase(used, "Spring_" + springs[n].a + "-" + springs[n].b);
eStart = base + "_Start";
eEnd = base + "_End";
_mAE_addConstraintPoint(dbNull, eStart, _mAE_nullExpr(springs[n].a, springs[n].aOff));
if (springs[n].bFixed) { 
_mAE_addConstraintPoint(dbNull, eEnd, _mAE_fixedExpr(springs[n].bFixed));
}
else {
_mAE_addConstraintPoint(dbNull, eEnd, _mAE_nullExpr(springs[n].b, springs[n].bOff));
}
lyrLine = _mAE_buildLine(comp, "MatterAE_" + base, _mAE_color("spring"), 11);
fx = lyrLine.property("ADBE Effect Parade");
fxEnable = fx.addProperty("ADBE Checkbox Control");
fxEnable.name = "Enable Coiled Spring";
fxEnable.property(1).setValue(1);
fxCoils = fx.addProperty("ADBE Slider Control");
fxCoils.name = "Coils";
fxCoils.property(1).setValue(18);
fxWidth = fx.addProperty("ADBE Slider Control");
fxWidth.name = "Spring Width";
fxWidth.property(1).setValue(20);
fxDepth = fx.addProperty("ADBE Slider Control");
fxDepth.name = "Spring Depth";
fxDepth.property(1).setValue(20);
fxRes = fx.addProperty("ADBE Slider Control");
fxRes.name = "Resolution";
fxRes.property(1).setValue(200);
_mAE_setPathExpr(lyrLine, _mAE_springPathExpr(eEnd, eStart, springs[n].rest));
made++;}
app.endUndoGroup();
return JSON.stringify({engineChanged: engineChanged, layerCount: made, success: true});
} catch (eMain) {app.endUndoGroup();
return JSON.stringify({error: "Render failed at line " + eMain.line + ": " + eMain.message});
}
}
function convertSelectedShapesToBezier() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
if (comp.selectedLayers.length === 0) { 
return JSON.stringify({error: "No layers selected"});
}
app.beginUndoGroup("MatterAE: Convert to Bezier");
var convertedCount = 0;
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var layer = comp.selectedLayers[i];
if (!(layer instanceof ShapeLayer)) { 
continue ;
}
var contents = layer.property("ADBE Root Vectors Group");
if (!contents) { 
continue ;
}
for (var j = 1; j <= contents.numProperties; j += 1) { 
var prop = contents.property(j);
_maeDeselectAllLayers(comp);
prop.selected = true;
try {
var cmdId = _bezierPathCmdId();
if (cmdId > 0) { 
app.executeCommand(cmdId);
convertedCount++;
}
} catch (e) {
}
prop.selected = false;}}
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
comp.selectedLayers[i].selected = true;}
app.endUndoGroup();
return JSON.stringify({count: convertedCount, success: true});
}
function matterAE_containsShapePath(prop) {
if (!prop) { 
return false;
}
var mn = prop.matchName;
if ((((mn === "ADBE Vector Shape - Group") || (mn === "ADBE Vector Shape - Rect")) || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
return true;
}
if (prop.numProperties) { 
for (var i = 1; i <= prop.numProperties; i += 1) { 
if (matterAE_containsShapePath(prop.property(i))) { 
return true;
}}
}
return false;
}
function splitShapeLayerIntoPaths(layer) {
var dups = [];
if (!(layer instanceof ShapeLayer)) { 
return dups;
}
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e) {return dups;
}
if (!contents) { 
return dups;
}
var pathIdx = [];
for (var j = 1; j <= contents.numProperties; j += 1) { 
var child = contents.property(j);
if ((child) && (matterAE_containsShapePath(child))) { 
pathIdx.push(j);
}}
if (pathIdx.length < 2) { 
return dups;
}
for (var k = 0; k < pathIdx.length; k += 1) { 
var dup = layer.duplicate();
dup.name = layer.name + " - " + k + 1;
dup.enabled = true;
var dupContents = dup.property("ADBE Root Vectors Group");
for (var r = pathIdx.length - 1; r >= 0; r--) { 
if (r === k) { 
continue ;
}
try {
dupContents.property(pathIdx[r]).remove();
} catch (e) {
}}
dups.push(dup);}
layer.enabled = false;
return dups;
}
function splitSelectedShapeLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
if (comp.selectedLayers.length === 0) { 
return JSON.stringify({error: "No layers selected. Select shape layers in the timeline first."});
}
app.beginUndoGroup("MatterAE: Split Shape Layers");
var createdCount = 0;
var processedLayers = 0;
var selLayers = [];
for (var s = 0; s < comp.selectedLayers.length; s += 1) { 
selLayers.push(comp.selectedLayers[s]);}
for (var i = 0; i < selLayers.length; i += 1) { 
var dups = splitShapeLayerIntoPaths(selLayers[i]);
if (dups.length > 0) { 
createdCount += dups.length;
processedLayers++;
}}
app.endUndoGroup();
return JSON.stringify({created: createdCount, layers: processedLayers, success: true});
}
function countSelectedTextLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
if ((comp.selectedLayers[i] instanceof TextLayer) && (comp.selectedLayers[i].enabled)) { 
count++;
}}
return JSON.stringify({count: count});
}
function _maeMeaningfulChars(str) {
var out = [];
if (!str) { 
return out;
}
for (var i = 0; i < str.length; i += 1) { 
var c = str.charAt(i);
if (((((c === " ") || (c === "\n")) || (c === "\r")) || (c === "\t")) || (c === "\f")) { 
continue ;
}
out.push(c);}
return out;
}
function _maeSourceText(textLayer) {
try {
var td = textLayer.property("ADBE Text Properties").property("ADBE Text Document").value;
return (td) && (td.text) ? td.text : "";
} catch (e) {return "";
}
}
function _maeNameTextShapes(layers, sourceText) {
var chars = _maeMeaningfulChars(sourceText);
var useChars = (chars.length === layers.length) && (layers.length > 0);
for (var n = 0; n < layers.length; n += 1) { 
var suffix = useChars ? chars[n] : String(n + 1);
try {
layers[n].name = "MAE-TXT " + suffix;
} catch (e) {
}}
}
function convertSelectedTextLayers(splitChars) {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var textLayers = [];
var otherLayers = [];
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var l = comp.selectedLayers[i];
if ((l instanceof TextLayer) && (l.enabled)) { 
textLayers.push(l);
}
else {
otherLayers.push(l);
}}
if (textLayers.length === 0) { 
return JSON.stringify({created: 0, success: true, textLayers: 0});
}
_activateAppOnly();
app.beginUndoGroup("MatterAE: Convert Text to Shapes");
try {
for (var i = 1; i <= comp.numLayers; i += 1) { 
comp.layer(i).selected = false;}
for (var i = 0; i < textLayers.length; i += 1) { 
textLayers[i].selected = true;}
var cmdId = _textToShapesCmdId();
if ((!cmdId) || (cmdId <= 0)) { 
app.endUndoGroup();
return JSON.stringify({error: "\'Create Shapes from Text\' menu command not found"});
}
app.executeCommand(cmdId);
var outlineLayers = [];
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
if (comp.selectedLayers[i] instanceof ShapeLayer) { 
outlineLayers.push(comp.selectedLayers[i]);
}}
if (outlineLayers.length === 0) { 
app.endUndoGroup();
return JSON.stringify({error: "After Effects did not create shape layers from the text. Click once inside the AE timeline to give AE focus, then try the conversion again."});
}
var finalLayers = [];
if (splitChars) { 
for (var i = 0; i < outlineLayers.length; i += 1) { 
var dups = splitShapeLayerIntoPaths(outlineLayers[i]);
if (dups.length > 0) { 
for (var dd = 0; dd < dups.length; dd += 1) { 
finalLayers.push(dups[dd]);}
}
else {
finalLayers.push(outlineLayers[i]);
}}
}
else {
finalLayers = outlineLayers;
}
_maeNameTextShapes(finalLayers, textLayers.length === 1 ? _maeSourceText(textLayers[0]) : "");
for (var i = 0; i < textLayers.length; i += 1) { 
try {
textLayers[i].enabled = false;
} catch (e) {
}}
for (var i = 1; i <= comp.numLayers; i += 1) { 
comp.layer(i).selected = false;}
for (var i = 0; i < finalLayers.length; i += 1) { 
try {
finalLayers[i].selected = true;
} catch (e) {
}}
for (var i = 0; i < otherLayers.length; i += 1) { 
try {
otherLayers[i].selected = true;
} catch (e) {
}}
app.endUndoGroup();
return JSON.stringify({created: finalLayers.length, success: true, textLayers: textLayers.length});
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Text conversion failed: " + e.message});
}
}
function countAllTextLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 1; i <= comp.numLayers; i += 1) { 
if ((comp.layer(i) instanceof TextLayer) && (comp.layer(i).enabled)) { 
count++;
}}
return JSON.stringify({count: count});
}
function convertAllTextLayers(splitChars) {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var textLayers = [];
for (var i = 1; i <= comp.numLayers; i += 1) { 
l = comp.layer(i);
if ((l instanceof TextLayer) && (l.enabled)) { 
textLayers.push(l);
}}
if (textLayers.length === 0) { 
return JSON.stringify({created: 0, success: true, textLayers: 0});
}
var doSplit = (splitChars === true) || (splitChars === "true");
_activateAppOnly();
app.beginUndoGroup("MatterAE: Convert All Text");
try {
var cmdId = _textToShapesCmdId();
if ((!cmdId) || (cmdId <= 0)) { 
app.endUndoGroup();
return JSON.stringify({error: "\'Create Shapes from Text\' menu command not found"});
}
var createdCount = 0;
var skippedCount = 0;
for (var i = 0; i < textLayers.length; i += 1) { 
var currentLayer = textLayers[i];
for (var j = 1; j <= comp.numLayers; j += 1) { 
comp.layer(j).selected = false;}
currentLayer.selected = true;
try {
app.executeCommand(cmdId);
} catch (execErr) {$.writeln("MatterAE: skipped text layer \'" + currentLayer.name + "\': " + execErr.message);
skippedCount++;
continue ;
}
var newLayers = [];
for (var k = 0; k < comp.selectedLayers.length; k += 1) { 
if (comp.selectedLayers[k] instanceof ShapeLayer) { 
newLayers.push(comp.selectedLayers[k]);
}}
if (newLayers.length === 0) { 
$.writeln("MatterAE: text layer \'" + currentLayer.name + "\' produced no shape layers");
skippedCount++;
continue ;
}
var producedForThis = [];
if (doSplit) { 
for (var k = 0; k < newLayers.length; k += 1) { 
var dups = splitShapeLayerIntoPaths(newLayers[k]);
if (dups.length > 0) { 
for (var dz = 0; dz < dups.length; dz += 1) { 
producedForThis.push(dups[dz]);}
createdCount += dups.length;
}
else {
producedForThis.push(newLayers[k]);
createdCount += 1;
}}
}
else {
for (var k = 0; k < newLayers.length; k += 1) { 
producedForThis.push(newLayers[k]);}
createdCount += newLayers.length;
}
_maeNameTextShapes(producedForThis, _maeSourceText(currentLayer));
try {
currentLayer.enabled = false;
} catch (e) {
}}
app.endUndoGroup();
if ((createdCount === 0) && (skippedCount > 0)) { 
return JSON.stringify({error: "After Effects did not create shape layers from the text. Click once inside the AE timeline to give AE focus, then try the conversion again."});
}
return JSON.stringify({created: createdCount, skipped: skippedCount, success: true, textLayers: textLayers.length});
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Text conversion failed: " + e.message});
}
}
function importConvertTextAndRead(compId, indicesJson, splitChars) {
try {
var comp = null;
for (var i = 1; i <= app.project.numItems; i += 1) { 
var it = app.project.item(i);
if ((it instanceof CompItem) && (it.id === compId)) { 
comp = it;
break ;
}}
if (!comp) { 
return JSON.stringify({error: "Composition not found"});
}
var indices = [];
try {
indices = JSON.parse(indicesJson);
} catch (eIdx) {indices = [];
}
var prevActive = app.project.activeItem;
try {
comp.openInViewer();
} catch (eOpen) {
}
for (var j = 1; j <= comp.numLayers; j += 1) { 
comp.layer(j).selected = false;}
for (var j = 0; j < indices.length; j += 1) { 
try {
comp.layer(indices[j]).selected = true;
} catch (eSel) {
}}
try {
convRes = JSON.parse(convertSelectedTextLayers(splitChars));
} catch (eC) {convRes = {error: "Text conversion failed"};
}
if ((convRes) && (convRes.error)) { 
try {
if ((prevActive) && (prevActive.openInViewer)) { 
prevActive.openInViewer();
}
} catch (eR0) {
}
return JSON.stringify({error: convRes.error});
}
var selLayers = [];
for (var j = 0; j < comp.selectedLayers.length; j += 1) { 
selLayers.push(comp.selectedLayers[j]);}
app.beginUndoGroup("MatterAE: Read Converted Layers");
try {
arrStr = processLayersForPhysics(selLayers, comp);
} catch (eImp) {app.endUndoGroup();
try {
if ((prevActive) && (prevActive.openInViewer)) { 
prevActive.openInViewer();
}
} catch (eR1) {
}
return JSON.stringify({error: "Layer read failed: " + eImp.toString()});
}
app.endUndoGroup();
try {
if ((prevActive) && (prevActive.openInViewer)) { 
prevActive.openInViewer();
}
} catch (eR2) {
}
return JSON.stringify({comp: {fps: comp.frameRate, height: comp.height, name: comp.name, width: comp.width}, created: ((convRes) && (convRes.created)) || (0), layers: JSON.parse(arrStr), textLayers: ((convRes) && (convRes.textLayers)) || (0)});
} catch (e) {return JSON.stringify({error: "importConvertTextAndRead failed: " + e.toString()});
}
}
function _maeMatIdentity() {
return {a: 1, b: 0, c: 0, d: 1, tx: 0, ty: 0};
}
function _maeMatMul(m2, m1) {
return {a: (m2.a * m1.a) + (m2.c * m1.b), b: (m2.b * m1.a) + (m2.d * m1.b), c: (m2.a * m1.c) + (m2.c * m1.d), d: (m2.b * m1.c) + (m2.d * m1.d), tx: (m2.a * m1.tx) + (m2.c * m1.ty) + m2.tx, ty: (m2.b * m1.tx) + (m2.d * m1.ty) + m2.ty};
}
function _maeMatInvert(m) {
var det = (m.a * m.d) - (m.b * m.c);
if ((det < 1e-12) && (det > -1e-12)) { 
return null;
}
var ia = m.d / det;
var ib = -m.b / det;
var ic = -m.c / det;
var id = m.a / det;
return {a: ia, b: ib, c: ic, d: id, tx: -((ia * m.tx) + (ic * m.ty)), ty: -((ib * m.tx) + (id * m.ty))};
}
function _maeMatPoint(m, x, y) {
return [(m.a * x) + (m.c * y) + m.tx, (m.b * x) + (m.d * y) + m.ty];
}
function _maeMatVec(m, x, y) {
return [(m.a * x) + (m.c * y), (m.b * x) + (m.d * y)];
}
function _maeXformMatrix(ax, ay, px, py, sxPct, syPct, rotDeg, skewDeg, skewAxisDeg) {
var L = {a: sxPct / 100, b: 0, c: 0, d: syPct / 100, tx: 0, ty: 0};
if (skewDeg) { 
var t = -Math.tan(skewDeg * (Math.PI / 180));
var xr = skewAxisDeg * (Math.PI / 180);
var cx = Math.cos(xr);
var sx = Math.sin(xr);
var Rx = {a: cx, b: sx, c: -sx, d: cx, tx: 0, ty: 0};
var Rxi = {a: cx, b: -sx, c: sx, d: cx, tx: 0, ty: 0};
var Sh = {a: 1, b: 0, c: t, d: 1, tx: 0, ty: 0};
L = _maeMatMul(_maeMatMul(Rx, _maeMatMul(Sh, Rxi)), L);
}
if (rotDeg) { 
var r = rotDeg * (Math.PI / 180);
var cr = Math.cos(r);
var sr = Math.sin(r);
L = _maeMatMul({a: cr, b: sr, c: -sr, d: cr, tx: 0, ty: 0}, L);
}
return {a: L.a, b: L.b, c: L.c, d: L.d, tx: px - ((L.a * ax) + (L.c * ay)), ty: py - ((L.b * ax) + (L.d * ay))};
}
function _maeReadRepeaterParams(rep) {
var p = {anchor: [0, 0], copies: null, offset: 0, order: 2, position: [100, 0], rotation: 0, scale: [100, 100]};
try {
p.copies = rep.property("ADBE Vector Repeater Copies").valueAtTime(0, false);
} catch (e0) {p.copies = null;
}
if (p.copies === null) { 
return null;
}
try {
p.offset = rep.property("ADBE Vector Repeater Offset").valueAtTime(0, false);
} catch (e1) {
}
try {
p.order = rep.property("ADBE Vector Repeater Order").valueAtTime(0, false);
} catch (e2) {
}
try {
var tr = rep.property("ADBE Vector Repeater Transform");
if (tr) { 
try {
var a = tr.property("ADBE Vector Repeater Anchor").valueAtTime(0, false);
p.anchor = [a[0], a[1]];
} catch (e3) {
}
try {
var q = tr.property("ADBE Vector Repeater Position").valueAtTime(0, false);
p.position = [q[0], q[1]];
} catch (e4) {
}
try {
var s = tr.property("ADBE Vector Repeater Scale").valueAtTime(0, false);
p.scale = [s[0], s[1]];
} catch (e5) {
}
try {
p.rotation = tr.property("ADBE Vector Repeater Rotation").valueAtTime(0, false);
} catch (e6) {
}
}
} catch (e7) {
}
return p;
}
function _maeRepeaterMatrixForIndex(rp, kFloat) {
var whole = Math.floor(kFloat);
var frac = kFloat - whole;
var F = _maeXformMatrix(rp.anchor[0], rp.anchor[1], rp.anchor[0] + rp.position[0], rp.anchor[1] + rp.position[1], rp.scale[0], rp.scale[1], rp.rotation, 0, 0);
var m = _maeMatIdentity();
if (whole >= 0) { 
for (var i = 0; i < whole; i += 1) { 
m = _maeMatMul(F, m);}
}
else {
var Finv = _maeMatInvert(F);
if (!Finv) { 
return null;
}
for (var i = 0; i < -whole; i += 1) { 
m = _maeMatMul(Finv, m);}
}
if (frac > 1e-09) { 
var Ff = _maeXformMatrix(rp.anchor[0], rp.anchor[1], rp.anchor[0] + (rp.position[0] * frac), rp.anchor[1] + (rp.position[1] * frac), 100 * Math.pow(rp.scale[0] / 100, frac), 100 * Math.pow(rp.scale[1] / 100, frac), rp.rotation * frac, 0, 0);
m = _maeMatMul(m, Ff);
}
return m;
}
function _maeGroupMatrixAtTime0(groupProp) {
var A = [0, 0];
var P = [0, 0];
var S = [100, 100];
var R = 0;
var SK = 0;
var SKA = 0;
try {
var x = groupProp.property("ADBE Vector Transform Group");
if (x) { 
try {
var a = x.property("ADBE Vector Anchor").valueAtTime(0, false);
A = [a[0], a[1]];
} catch (e1) {
}
try {
var p = x.property("ADBE Vector Position").valueAtTime(0, false);
P = [p[0], p[1]];
} catch (e2) {
}
try {
var s = x.property("ADBE Vector Scale").valueAtTime(0, false);
S = [s[0], s[1]];
} catch (e3) {
}
try {
R = x.property("ADBE Vector Rotation").valueAtTime(0, false);
} catch (e4) {
}
try {
SK = x.property("ADBE Vector Skew").valueAtTime(0, false);
} catch (e5) {
}
try {
SKA = x.property("ADBE Vector Skew Axis").valueAtTime(0, false);
} catch (e6) {
}
}
} catch (e7) {
}
return _maeXformMatrix(A[0], A[1], P[0], P[1], S[0], S[1], R, SK, SKA);
}
function _maeTransformPathProp(pathProp, m) {
var shapeProp = pathProp.property("ADBE Vector Shape");
var sh = shapeProp.valueAtTime(0, false);
var nv = [];
var ni = [];
var no = [];
for (var i = 0; i < sh.vertices.length; i += 1) { 
nv.push(_maeMatPoint(m, sh.vertices[i][0], sh.vertices[i][1]));
ni.push(_maeMatVec(m, sh.inTangents[i][0], sh.inTangents[i][1]));
no.push(_maeMatVec(m, sh.outTangents[i][0], sh.outTangents[i][1]));}
var ns = new Shape();
ns.vertices = nv;
ns.inTangents = ni;
ns.outTangents = no;
ns.closed = sh.closed;
try {
shapeProp.setValue(ns);
} catch (e) {try {
shapeProp.setValueAtTime(0, ns);
} catch (e2) {
}
}
}
function _maeShiftParametricShape(el, m) {
var isTranslation = (((((m.a - 1) < 1e-09) && ((m.a - 1) > -1e-09)) && ((m.b < 1e-09) && (m.b > -1e-09))) && ((m.c < 1e-09) && (m.c > -1e-09))) && (((m.d - 1) < 1e-09) && ((m.d - 1) > -1e-09));
if (!isTranslation) { 
return;
}
var mn = el.matchName;
var posName = null;
if (mn === "ADBE Vector Shape - Rect") { 
posName = "ADBE Vector Rect Position";
}
else if (mn === "ADBE Vector Shape - Ellipse") {
posName = "ADBE Vector Ellipse Position";
}
else {
if (mn === "ADBE Vector Shape - Star") { 
posName = "ADBE Vector Star Position";
}
}
if (!posName) { 
return;
}
try {
var pp = el.property(posName);
var pv = pp.valueAtTime(0, false);
pp.setValue([pv[0] + m.tx, pv[1] + m.ty]);
} catch (e) {
}
}
function _maeTransformTree(prop, m, chain) {
var conj = m;
var inv = _maeMatInvert(chain);
if (inv) { 
conj = _maeMatMul(inv, _maeMatMul(m, chain));
}
for (var i = 1; i <= prop.numProperties; i += 1) { 
var child = prop.property(i);
if (!child) { 
continue ;
}
var mn = child.matchName;
if (mn === "ADBE Vector Shape - Group") { 
try {
_maeTransformPathProp(child, conj);
} catch (e1) {
}
}
else if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) {
_maeShiftParametricShape(child, conj);
}
else if (mn === "ADBE Vector Group") {
var inner = null;
try {
inner = child.property("ADBE Vectors Group");
} catch (e2) {inner = null;
}
if (inner) { 
_maeTransformTree(inner, m, _maeMatMul(chain, _maeGroupMatrixAtTime0(child)));
}
}
else {
if ((mn === "ADBE Vector Graphic - G-Fill") || (mn === "ADBE Vector Graphic - G-Stroke")) { 
try {
var sp = child.property("ADBE Vector Grad Start Pt");
var v1 = sp.valueAtTime(0, false);
sp.setValue(_maeMatPoint(conj, v1[0], v1[1]));
} catch (e3) {
}
try {
var ep = child.property("ADBE Vector Grad End Pt");
var v2 = ep.valueAtTime(0, false);
ep.setValue(_maeMatPoint(conj, v2[0], v2[1]));
} catch (e4) {
}
}
}}
}
function _maeTransformElement(el, m) {
var mn = el.matchName;
if (mn === "ADBE Vector Shape - Group") { 
try {
_maeTransformPathProp(el, m);
} catch (e1) {
}
return;
}
if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
_maeShiftParametricShape(el, m);
return;
}
if (mn === "ADBE Vector Group") { 
var inner = null;
try {
inner = el.property("ADBE Vectors Group");
} catch (e2) {inner = null;
}
if (inner) { 
_maeTransformTree(inner, m, _maeGroupMatrixAtTime0(el));
}
}
}
function _maeIsRenderContent(mn) {
return ((((mn === "ADBE Vector Shape - Group") || (mn === "ADBE Vector Group")) || (mn === "ADBE Vector Shape - Rect")) || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star");
}
function _maeRemoveFirstEnabledRepeater(container) {
for (var i = 1; i <= container.numProperties; i += 1) { 
var c = container.property(i);
if (((c) && (c.matchName === "ADBE Vector Filter - Repeater")) && (c.enabled)) { 
try {
c.remove();
return "";
} catch (e1) {
}
try {
container.property(i).enabled = false;
return "";
} catch (e2) {
}
return "Could not remove the Repeater after baking";
}}
return "";
}
function _maeExpandOneRepeater(container, rep) {
var rp = _maeReadRepeaterParams(rep);
if (rp === null) { 
return "Could not read the Repeater\'s Copies value";
}
var n = Math.floor(rp.copies + 1e-04);
var repIdx = rep.propertyIndex;
var contentIdx = [];
for (var i = 1; i < repIdx; i += 1) { 
var ch = container.property(i);
if (!ch) { 
continue ;
}
if ((_maeIsRenderContent(ch.matchName)) && (ch.enabled !== false)) { 
contentIdx.push(i);
}}
var cnt = contentIdx.length;
if (n <= 0) { 
for (var i = 0; i < cnt; i += 1) { 
try {
container.property(contentIdx[i]).enabled = false;
} catch (e1) {
}}
return _maeRemoveFirstEnabledRepeater(container);
}
_maeRptBudget -= (cnt * (n - 1));
if (_maeRptBudget < 0) { 
return "Too many baked copies (safety limit reached). Reduce the Repeater\'s Copies value and try again.";
}
var above = rp.order === 1;
var insertedTotal = 0;
if ((cnt > 0) && (n > 1)) { 
var firstIdx = contentIdx[0];
var lastIdx = contentIdx[cnt - 1];
for (var k = 1; k < n; k += 1) { 
var mk = _maeRepeaterMatrixForIndex(rp, rp.offset + k);
if (mk === null) { 
continue ;
}
for (var i = 0; i < cnt; i += 1) { 
var srcIdx = above ? contentIdx[i] + insertedTotal : contentIdx[i];
var target = above ? firstIdx + i : lastIdx + insertedTotal + 1;
var src = null;
try {
src = container.property(srcIdx);
} catch (eS) {src = null;
}
if (!src) { 
return "Could not re-resolve shape content for baking";
}
var dup = null;
try {
dup = src.duplicate();
} catch (eD) {dup = null;
}
if (!dup) { 
return "Could not duplicate shape content for baking";
}
try {
dup.moveTo(target);
} catch (eM) {
}
var moved = null;
try {
moved = container.property(target);
} catch (eF) {moved = null;
}
if (!moved) { 
return "Could not re-resolve a baked copy after moving it";
}
_maeTransformElement(moved, mk);
insertedTotal++;}}
}
if ((rp.offset > 1e-09) || (rp.offset < -1e-09)) { 
var m0 = _maeRepeaterMatrixForIndex(rp, rp.offset);
if (m0 !== null) { 
var shift = above ? insertedTotal : 0;
for (var i = 0; i < cnt; i += 1) { 
var el = null;
try {
el = container.property(contentIdx[i] + shift);
} catch (eO) {el = null;
}
if (el) { 
_maeTransformElement(el, m0);
}}
}
}
return _maeRemoveFirstEnabledRepeater(container);
}
function _maeExpandRepeatersInContainer(container) {
for (var i = 1; i <= container.numProperties; i += 1) { 
var ch = container.property(i);
if ((ch) && (ch.matchName === "ADBE Vector Group")) { 
var inner = null;
try {
inner = ch.property("ADBE Vectors Group");
} catch (e1) {inner = null;
}
if (inner) { 
var errInner = _maeExpandRepeatersInContainer(inner);
if (errInner !== "") { 
return errInner;
}
}
}}
var guard = 0;
while (guard < 64) {
guard++;
var rep = null;
for (var i = 1; i <= container.numProperties; i += 1) { 
var c = container.property(i);
if (((c) && (c.matchName === "ADBE Vector Filter - Repeater")) && (c.enabled)) { 
rep = c;
break ;
}}
if (!rep) { 
break ;
}
var err = _maeExpandOneRepeater(container, rep);
if (err !== "") { 
return err;
}
}
return "";
}
function _maeConvertParametricInLayer(layer) {
function hasParametric(prop) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var c = prop.property(i);
if (!c) { 
continue ;
}
var mn = c.matchName;
if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
return true;
}
if (((c.numProperties) && (c.numProperties > 0)) && (hasParametric(c))) { 
return true;
}}
return false;
}
function walkAndConvert(prop) {
for (var j = prop.numProperties; j >= 1; j--) { 
var child = prop.property(j);
if (!child) { 
continue ;
}
var mn = child.matchName;
if (((mn === "ADBE Vector Shape - Rect") || (mn === "ADBE Vector Shape - Ellipse")) || (mn === "ADBE Vector Shape - Star")) { 
_maeDeselectAllLayers(layer.containingComp);
child.selected = true;
try {
var cmdId = _bezierPathCmdId();
if (cmdId > 0) { 
app.executeCommand(cmdId);
try {
child.remove();
} catch (eR) {
}
converted++;
}
} catch (eC) {
}
}
else {
if (((mn === "ADBE Vectors Group") || (mn === "ADBE Vector Group")) || (child.numProperties > 0)) { 
walkAndConvert(child);
}
}}
}
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e0) {return 0;
}
if (!contents) { 
return 0;
}
if (!hasParametric(contents)) { 
return 0;
}
var converted = 0;
walkAndConvert(contents);
return converted;
}
function _maeContainsEnabledRepeater(prop) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var c = prop.property(i);
if (!c) { 
continue ;
}
if (c.matchName === "ADBE Vector Filter - Repeater") { 
if (c.enabled !== false) { 
return true;
}
}
else {
if ((c.numProperties) && (c.numProperties > 0)) { 
if (_maeContainsEnabledRepeater(c)) { 
return true;
}
}
}}
return false;
}
function _maeShapeLayerHasRepeater(layer) {
if (!(layer instanceof ShapeLayer)) { 
return false;
}
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e) {return false;
}
if (!contents) { 
return false;
}
return _maeContainsEnabledRepeater(contents);
}
function countSelectedRepeaterLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var l = comp.selectedLayers[i];
if ((l.enabled) && (_maeShapeLayerHasRepeater(l))) { 
count++;
}}
return JSON.stringify({count: count});
}
function countAllRepeaterLayers() {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({count: 0});
}
var count = 0;
for (var i = 1; i <= comp.numLayers; i += 1) { 
var l = comp.layer(i);
if ((l.enabled) && (_maeShapeLayerHasRepeater(l))) { 
count++;
}}
return JSON.stringify({count: count});
}
function _maeBakeRepeaterLayer(layer) {
var dup = null;
try {
dup = layer.duplicate();
} catch (eDup) {dup = null;
}
if (!dup) { 
return {error: "Could not duplicate the layer"};
}
try {
dup.name = "MAE-RPT " + layer.name;
} catch (eN) {
}
dup.enabled = true;
try {
dup.selected = false;
} catch (eS) {
}
_maeConvertParametricInLayer(dup);
_maeRptBudget = 1500;
var contents = null;
try {
contents = dup.property("ADBE Root Vectors Group");
} catch (eC) {contents = null;
}
if (!contents) { 
try {
dup.remove();
} catch (eR1) {
}
return {error: "Layer has no shape contents"};
}
var err = "";
try {
err = _maeExpandRepeatersInContainer(contents);
} catch (eX) {err = "Bake failed: " + eX.message;
}
if (err !== "") { 
try {
dup.remove();
} catch (eR2) {
}
return {error: err};
}
layer.enabled = false;
return {layer: dup};
}
function _maeCollectPathIndexPaths(prop, trail, out) {
for (var i = 1; i <= prop.numProperties; i += 1) { 
var c = prop.property(i);
if (!c) { 
continue ;
}
if (c.matchName === "ADBE Vector Shape - Group") { 
out.push(trail.concat([i]));
}
else {
if (c.matchName === "ADBE Vector Group") { 
var inner = null;
try {
inner = c.property("ADBE Vectors Group");
} catch (e) {inner = null;
}
if (inner) { 
_maeCollectPathIndexPaths(inner, trail.concat([i]), out);
}
}
}}
}
function _maeResolvePathIndexPath(contents, trail) {
var cur = contents;
for (var d = 0; d < trail.length; d += 1) { 
var p = null;
try {
p = cur.property(trail[d]);
} catch (e1) {return null;
}
if (!p) { 
return null;
}
if (d === (trail.length - 1)) { 
return p;
}
try {
cur = p.property("ADBE Vectors Group");
} catch (e2) {return null;
}
if (!cur) { 
return null;
}}
return null;
}
function _maeSplitLayerPerPath(layer) {
var dups = [];
var contents = null;
try {
contents = layer.property("ADBE Root Vectors Group");
} catch (e0) {return dups;
}
if (!contents) { 
return dups;
}
var trails = [];
_maeCollectPathIndexPaths(contents, [], trails);
if (trails.length < 2) { 
return dups;
}
for (var k = 0; k < trails.length; k += 1) { 
var dup = null;
try {
dup = layer.duplicate();
} catch (eD) {dup = null;
}
if (!dup) { 
continue ;
}
dup.name = layer.name + " - " + k + 1;
dup.enabled = true;
var dc = null;
try {
dc = dup.property("ADBE Root Vectors Group");
} catch (e1) {dc = null;
}
if (!dc) { 
continue ;
}
for (var r = trails.length - 1; r >= 0; r--) { 
if (r === k) { 
continue ;
}
var victim = _maeResolvePathIndexPath(dc, trails[r]);
if (victim) { 
try {
victim.remove();
} catch (e2) {
}
}}
dups.push(dup);}
layer.enabled = false;
return dups;
}
function convertSelectedRepeaterLayers(mode) {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var targets = [];
var others = [];
for (var i = 0; i < comp.selectedLayers.length; i += 1) { 
var l = comp.selectedLayers[i];
if ((l.enabled) && (_maeShapeLayerHasRepeater(l))) { 
targets.push(l);
}
else {
others.push(l);
}}
if (targets.length === 0) { 
return JSON.stringify({created: 0, repeaterLayers: 0, success: true});
}
var split = mode === "layers";
_activateAppOnly();
app.beginUndoGroup("MatterAE: Bake Repeaters");
try {
var finalLayers = [];
var failures = [];
for (var i = 0; i < targets.length; i += 1) { 
var res = _maeBakeRepeaterLayer(targets[i]);
if (res.error) { 
failures.push(targets[i].name + ": " + res.error);
continue ;
}
if (split) { 
var dups = _maeSplitLayerPerPath(res.layer);
if (dups.length > 0) { 
for (var d = 0; d < dups.length; d += 1) { 
finalLayers.push(dups[d]);}
}
else {
finalLayers.push(res.layer);
}
}
else {
finalLayers.push(res.layer);
}}
for (var i = 1; i <= comp.numLayers; i += 1) { 
comp.layer(i).selected = false;}
for (var i = 0; i < finalLayers.length; i += 1) { 
try {
finalLayers[i].selected = true;
} catch (eS1) {
}}
for (var i = 0; i < others.length; i += 1) { 
try {
others[i].selected = true;
} catch (eS2) {
}}
app.endUndoGroup();
if ((finalLayers.length === 0) && (failures.length > 0)) { 
return JSON.stringify({error: "Repeater bake failed - " + failures.join(" / ")});
}
var out = {created: finalLayers.length, repeaterLayers: targets.length, success: true};
if (failures.length > 0) { 
out.skipped = failures.length;
}
return JSON.stringify(out);
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Repeater bake failed: " + e.message});
}
}
function convertAllRepeaterLayers(mode) {
var comp = app.project.activeItem;
if ((!comp) || (!(comp instanceof CompItem))) { 
return JSON.stringify({error: "No active composition"});
}
var targets = [];
for (var i = 1; i <= comp.numLayers; i += 1) { 
var l = comp.layer(i);
if ((l.enabled) && (_maeShapeLayerHasRepeater(l))) { 
targets.push(l);
}}
if (targets.length === 0) { 
return JSON.stringify({created: 0, repeaterLayers: 0, success: true});
}
var split = mode === "layers";
_activateAppOnly();
app.beginUndoGroup("MatterAE: Bake All Repeaters");
try {
var createdCount = 0;
var failures = [];
for (var i = 0; i < targets.length; i += 1) { 
var res = _maeBakeRepeaterLayer(targets[i]);
if (res.error) { 
failures.push(targets[i].name + ": " + res.error);
continue ;
}
if (split) { 
var dups = _maeSplitLayerPerPath(res.layer);
createdCount += dups.length > 0 ? dups.length : 1;
}
else {
createdCount += 1;
}}
app.endUndoGroup();
if ((createdCount === 0) && (failures.length > 0)) { 
return JSON.stringify({error: "Repeater bake failed - " + failures.join(" / ")});
}
var out = {created: createdCount, repeaterLayers: targets.length, success: true};
if (failures.length > 0) { 
out.skipped = failures.length;
}
return JSON.stringify(out);
} catch (e) {app.endUndoGroup();
return JSON.stringify({error: "Repeater bake failed: " + e.message});
}
}
function getMatterAESavesComp(createIfMissing) {
for (var i = 1; i <= app.project.numItems; i += 1) { 
if ((app.project.item(i) instanceof CompItem) && (app.project.item(i).name === "__MatterAE_Saves")) { 
return app.project.item(i);
}}
if (createIfMissing) { 
var comp = app.project.items.addComp("__MatterAE_Saves", 100, 100, 1, 1, 1);
comp.hideShyLayers = true;
return comp;
}
return null;
}
function saveMatterAEProject(filePath) {
var file = new File(filePath);
if (!file.exists) { 
return JSON.stringify({error: "Temp file not found"});
}
try {
file.open("r");
file.encoding = "UTF-8";
jsonStr = file.read();
file.close();
} catch (e) {return JSON.stringify({error: "Cannot read file: " + e.message});
}
try {
payload = JSON.parse(jsonStr);
} catch (e) {return JSON.stringify({error: "Invalid JSON: " + e.message});
}
var saveName = payload.name;
var data = JSON.stringify(payload.data);
var comp = getMatterAESavesComp(true);
var overwritten = false;
for (var i = 1; i <= comp.numLayers; i += 1) { 
if (comp.layer(i).name === saveName) { 
comp.layer(i).property("ADBE Text Properties").property("ADBE Text Document").setValue(new TextDocument(data));
overwritten = true;
break ;
}}
if (!overwritten) { 
var textLayer = comp.layers.addText(data);
textLayer.name = saveName;
}
return JSON.stringify({overwritten: overwritten, success: true});
}
function loadMatterAEProject(saveName) {
var comp = getMatterAESavesComp(false);
if (!comp) { 
return JSON.stringify({error: "No saved projects found"});
}
for (var i = 1; i <= comp.numLayers; i += 1) { 
if (comp.layer(i).name === saveName) { 
var textDoc = comp.layer(i).property("ADBE Text Properties").property("ADBE Text Document").value;
return textDoc.text;
}}
return JSON.stringify({error: "Project \'" + saveName + "\' not found"});
}
function listMatterAEProjects() {
var comp = getMatterAESavesComp(false);
if (!comp) { 
return JSON.stringify([]);
}
var names = [];
for (var i = 1; i <= comp.numLayers; i += 1) { 
names.push(comp.layer(i).name);}
return JSON.stringify(names);
}
function matterAE_diag() {
var info = {aeLanguage: "", aeVersion: "", bezierCmdLookup: 0, bezierCmdResolved: 0, bezierVariantDe: 0, bezierVariantEnLower: 0, compName: "", hasActiveComp: false, numLayers: 0, os: "", shapeLayerCount: 0, textCmdLookup: 0, textCmdResolved: 0, textVariantDe: 0};
try {
info.aeVersion = String(app.version);
} catch (e) {
}
try {
info.aeLanguage = String(app.isoLanguage);
} catch (e) {
}
try {
info.os = String($.os);
} catch (e) {
}
try {
var comp = app.project.activeItem;
if ((comp) && (comp instanceof CompItem)) { 
info.hasActiveComp = true;
info.compName = String(comp.name);
info.numLayers = comp.numLayers;
for (var i = 1; i <= comp.numLayers; i += 1) { 
try {
if (comp.layer(i) instanceof ShapeLayer) { 
info.shapeLayerCount++;
}
} catch (e) {
}}
}
} catch (e) {
}
try {
info.bezierCmdLookup = app.findMenuCommandId("Convert To Bezier Path");
} catch (e) {
}
try {
info.bezierCmdResolved = _bezierPathCmdId();
} catch (e) {
}
try {
info.textCmdLookup = app.findMenuCommandId("Create Shapes from Text");
} catch (e) {
}
try {
info.textCmdResolved = _textToShapesCmdId();
} catch (e) {
}
try {
info.bezierVariantEnLower = app.findMenuCommandId("Convert to Bezier Path");
} catch (e) {
}
try {
info.bezierVariantDe = app.findMenuCommandId("In B" + String.fromCharCode(233) + "zier-Pfad umwandeln");
} catch (e) {
}
try {
info.textVariantDe = app.findMenuCommandId("Formen aus Text erstellen");
} catch (e) {
}
try {
return JSON.stringify(info);
} catch (eStr) {return "{\"error\":\"diag stringify failed\"}";
}
}
if (typeof JSON !== "object") { 
JSON = {};
}
(function () {
function f(n) {
return n < 10 ? "0" + n : n;
}
function this_value() {
return this.valueOf();
}
function quote(string) {
rx_escapable.lastIndex = 0;
return rx_escapable.test(string) ? "\"" + string.replace(rx_escapable, function (a) {
var c = meta[a];
return typeof c === "string" ? c : "\\u" + ("0000" + a.charCodeAt(0).toString(16)).slice(-4);
}) + "\"" : "\"" + string + "\"";
}
function str(key, holder) {
var mind = gap;
var value = holder[key];
if (((value) && (typeof value === "object")) && (typeof value.toJSON === "function")) { 
value = value.toJSON(key);
}
if (typeof rep === "function") { 
value = rep.call(holder, key, value);
}
switch (typeof value) { 
case "string":
return quote(value);
case "number":
return isFinite(value) ? String(value) : "null";
case "boolean":
case "null":
return String(value);
case "object":
if (!value) { 
return "null";
}
gap += indent;
partial = [];
if (Object.prototype.toString.apply(value) === "[object Array]") { 
length = value.length;
for (var i = 0; i < length; i += 1) { 
partial[i] = (str(i, value)) || ("null");}
v = partial.length === 0 ? "[]" : gap ? "[\n" + gap + partial.join(",\n" + gap) + "\n" + mind + "]" : "[" + partial.join(",") + "]";
gap = mind;
return v;
}
if ((rep) && (typeof rep === "object")) { 
length = rep.length;
for (var i = 0; i < length; i += 1) { 
if (typeof rep[i] === "string") { 
k = rep[i];
v = str(k, value);
if (v) { 
partial.push(quote(k) + gap ? ": " : ":" + v);
}
}}
}
else {
for (var k in value) { 
if (Object.prototype.hasOwnProperty.call(value, k)) { 
v = str(k, value);
if (v) { 
partial.push(quote(k) + gap ? ": " : ":" + v);
}
}
}
}
v = partial.length === 0 ? "{}" : gap ? "{\n" + gap + partial.join(",\n" + gap) + "\n" + mind + "}" : "{" + partial.join(",") + "}";
gap = mind;
return v;
}
}
"use strict";
var rx_one = /^[\],:{}\s]*$/;
var rx_two = /\\(?:["\\\/bfnrt]|u[0-9a-fA-F]{4})/g;
var rx_three = /"[^"\\\n\r]*"|true|false|null|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?/g;
var rx_four = /(?:^|:|,)(?:\s*\[)+/g;
var rx_escapable = /[\\"\u0000-\u001f\u007f-\u009f\u00ad\u0600-\u0604\u070f\u17b4\u17b5\u200c-\u200f\u2028-\u202f\u2060-\u206f\ufeff\ufff0-\uffff]/g;
var rx_dangerous = /[\u0000\u00ad\u0600-\u0604\u070f\u17b4\u17b5\u200c-\u200f\u2028-\u202f\u2060-\u206f\ufeff\ufff0-\uffff]/g;
if (typeof Date.prototype.toJSON !== "function") { 
Date.prototype.toJSON = function () {
return isFinite(this.valueOf()) ? this.getUTCFullYear() + "-" + f(this.getUTCMonth() + 1) + "-" + f(this.getUTCDate()) + "T" + f(this.getUTCHours()) + ":" + f(this.getUTCMinutes()) + ":" + f(this.getUTCSeconds()) + "Z" : null;
};
Boolean.prototype.toJSON = this_value;
Number.prototype.toJSON = this_value;
String.prototype.toJSON = this_value;
}
if (typeof JSON.stringify !== "function") { 
meta = {"\b": "\\b", "\t": "\\t", "\n": "\\n", "\f": "\\f", "\r": "\\r", "\"": "\\\"", "\\": "\\\\"};
JSON.stringify = function (value, replacer, space) {
gap = "";
indent = "";
if (typeof space === "number") { 
for (var i = 0; i < space; i += 1) { 
indent += " ";}
}
else {
if (typeof space === "string") { 
indent = space;
}
}
rep = replacer;
if (((replacer) && (typeof replacer !== "function")) && ((typeof replacer !== "object") || (typeof replacer.length !== "number"))) { 
throw new Error("JSON.stringify");
}
return str("", {"": value});
};
}
if (typeof JSON.parse !== "function") { 
JSON.parse = function (text, reviver) {
function walk(holder, key) {
var value = holder[key];
if ((value) && (typeof value === "object")) { 
for (var k in value) { 
if (Object.prototype.hasOwnProperty.call(value, k)) { 
v = walk(value, k);
if (v !== undefined) { 
value[k] = v;
}
else {
delete value[k];
}
}
}
}
return reviver.call(holder, key, value);
}
text = String(text);
rx_dangerous.lastIndex = 0;
if (rx_dangerous.test(text)) { 
text = text.replace(rx_dangerous, function (a) {
return "\\u" + ("0000" + a.charCodeAt(0).toString(16)).slice(-4);
});
}
if (rx_one.test(text.replace(rx_two, "@").replace(rx_three, "]").replace(rx_four, ""))) { 
j = eval("(" + text + ")");
return typeof reviver === "function" ? walk({"": j}, "") : j;
}
throw new SyntaxError("JSON.parse");
};
}
})();
var LITE_MAX_DURATION = 3;
var MATTERAE_LIC_SALT = "mAE-1f6-3b9bff-orbit-x7q2";
var MATTERAE_EDU_SALT = "mAE-edu-k7v2-baker-x91q-oktober";
var _maeAlphaRender = null;
var _mAE_EH = "function _mp(nm,ox,oy){var L=thisComp.layer(nm);var rr=degreesToRadians(L.rotation-L.rotation.valueAtTime(0));var cc=Math.cos(rr),ss=Math.sin(rr);var p=L.position;return [p[0]+ox*cc-oy*ss,p[1]+ox*ss+oy*cc];}\n";
var _mAE_NRES = "function nP(nm){var L=null;try{L=thisComp.layer(nm);}catch(e){L=null;}if(L==null||L.index==thisLayer.index){return null;}var v=L.toComp(L.anchorPoint);if(v.length>2){v=[v[0],v[1]];}return v;}";
var _mAE_DBRES = "var dbLayer=thisComp.layer(\"MatterAE_Constraints\");function eP(nm){var v=null;try{v=dbLayer.toComp(dbLayer.effect(nm)(1));}catch(e){v=null;}if(v!=null&&v.length>2){v=[v[0],v[1]];}return v;}";
var _maeRptBudget = 0;