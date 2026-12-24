package io.atmos.weather.widgets.game.three

/**
 * How the world is painted: flat warm colours in two or three steps of light, cool soft shadows, a rim
 * of sky on every edge, the shine of hair in a ring, thin coloured outlines, and a little paper in
 * everything. All original; GLSL ES 3.00.
 */
internal object Shaders {
    private const val HEAD = "#version 300 es\n"
    private const val COMMON = """
precision highp float; precision highp int; precision highp sampler2DShadow;
uniform vec3 uCam; uniform float uTime; uniform vec4 uWind;
"""
    /** What moves the points: bones, copies, wind. */
    private const val PLACE = """
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aNrm; layout(location=2) in vec4 aSoft; layout(location=3) in vec4 aCol; layout(location=4) in vec2 aUv; layout(location=5) in vec4 aBone; layout(location=6) in vec4 aWgt; layout(location=9) in vec4 aKind;
#ifdef COPIES
layout(location=7) in vec4 iPlace; layout(location=8) in vec4 iLook;
#endif
#ifdef BONES
uniform vec4 uBone[192];
#endif
uniform mat4 uModel; uniform vec4 uPush[6];
void place(out vec3 p, out vec3 n, out vec3 s) {
  p = aPos; n = aNrm.xyz; s = aSoft.xyz;
#ifdef BONES
  ivec4 b = ivec4(aBone) * 3; vec4 r0 = uBone[b.x]*aWgt.x + uBone[b.y]*aWgt.y + uBone[b.z]*aWgt.z + uBone[b.w]*aWgt.w; vec4 r1 = uBone[b.x+1]*aWgt.x + uBone[b.y+1]*aWgt.y + uBone[b.z+1]*aWgt.z + uBone[b.w+1]*aWgt.w; vec4 r2 = uBone[b.x+2]*aWgt.x + uBone[b.y+2]*aWgt.y + uBone[b.z+2]*aWgt.z + uBone[b.w+2]*aWgt.w;
  vec4 q = vec4(p, 1.0); p = vec3(dot(r0,q), dot(r1,q), dot(r2,q)); n = vec3(dot(r0.xyz,n), dot(r1.xyz,n), dot(r2.xyz,n)); s = vec3(dot(r0.xyz,s), dot(r1.xyz,s), dot(r2.xyz,s));
#endif
#ifdef COPIES
  float c = cos(iLook.x), k = sin(iLook.x); mat3 R = mat3(c,0.,-k, 0.,1.,0., k,0.,c); p = R * p * vec3(iPlace.w, iPlace.w * iLook.y, iPlace.w); n = R * n; s = R * s; p += iPlace.xyz;
#else
  p = (uModel * vec4(p, 1.0)).xyz; n = mat3(uModel) * n; s = mat3(uModel) * s;
#endif
  float sway = aKind.w / 255.0;
  if (sway > 0.0) { float ph = dot(p.xz, vec2(.35,.27)); float gust = .55 + .45 * sin(uTime * .7 + ph * .6); vec2 w = uWind.xy * (gust * (.6 + .4 * sin(uTime * 2.3 + ph * 3.0 + aPos.y * 2.0)) + .16 * sin(uTime * 5.1 + ph * 9.0)); p.xz += w * sway; p.y -= dot(w, w) * sway * .35;
    for (int i = 0; i < 6; i++) { vec2 d = p.xz - uPush[i].xy; float r = uPush[i].z; float f = r > 0.0 ? max(0.0, 1.0 - length(d) / r) * uPush[i].w : 0.0; p.xz += normalize(d + vec2(1e-4)) * f * sway * .9; p.y -= abs(f) * sway * .5; } }
}
"""
    fun toonVertex(defs: String) = HEAD + defs + COMMON + PLACE + """
uniform mat4 uVP; uniform mat4 uSunVP; uniform vec4 uPal[32]; uniform float uOutline; uniform float uWindow;
out vec3 vPos; out vec3 vN; out vec4 vCol; out vec2 vUv; out vec4 vSun; flat out vec3 vKind;
void main() {
  vec3 p, n, s; place(p, n, s); vKind = vec3(aKind.xyz);
#ifdef OUTLINE
  vec4 c0 = uVP * vec4(p, 1.0); float w = uOutline * aSoft.w * clamp(c0.w, 1.0, 9.0); p += normalize(s + vec3(1e-5)) * w;
#endif
  vPos = p; vN = n; vUv = aUv; vCol = aCol; int k = int(aKind.x + .5); vCol.rgb *= uPal[k].rgb; if (k == 30) vKind.z = uWindow * 255.0;
#ifdef COPIES
  vCol.rgb *= mix(vec3(1.0), vec3(1.0 + iLook.z, 1.0 + iLook.z * .6 + iLook.w * .4, 1.0 - iLook.z * .5), 1.0);
#endif
  vSun = uSunVP * vec4(p + normalize(n + vec3(1e-5)) * .025, 1.0); gl_Position = uVP * vec4(p, 1.0);
}
"""
    const val LIGHT = """
uniform vec3 uSun; uniform vec3 uSunCol; uniform vec3 uSky; uniform vec3 uLow; uniform vec3 uShade; uniform vec4 uFog; uniform vec3 uFogSun; uniform vec4 uLamp[8]; uniform vec4 uLampCol[8]; uniform int uLamps; uniform sampler2DShadow uShadow; uniform sampler2D uPaper; uniform float uShadowOn;
float sunlight(vec4 q, float nl) { if (uShadowOn < .5) return 1.0; vec3 c = q.xyz * .5 + .5; if (c.x < .01 || c.x > .99 || c.y < .01 || c.y > .99 || c.z > .999) return 1.0; vec2 t = vec2(1.0 / 2048.0); c.z -= .0009; float s = 0.0; s += texture(uShadow, c + vec3(-.75,-.75,0.)*vec3(t,1.)); s += texture(uShadow, c + vec3(.75,-.75,0.)*vec3(t,1.)); s += texture(uShadow, c + vec3(-.75,.75,0.)*vec3(t,1.)); s += texture(uShadow, c + vec3(.75,.75,0.)*vec3(t,1.)); vec2 e = min(c.xy, 1.0 - c.xy); return mix(1.0, s * .25, smoothstep(.01, .07, min(e.x, e.y))); }
/* Far things fade into the air; low ground mist lies in the hollows and glows towards the sun. */
vec3 haze(vec3 col, vec3 p) { vec3 d = p - uCam; float l = length(d); float f = 1.0 - exp(-pow(max(0.0, l - uFog.w) * .012 * uFogSun.z, 1.35)); float g = pow(max(0.0, dot(d / max(l, 1e-3), uSun)), 6.0); float m = uFogSun.x * exp(-max(0.0, p.y + .3) * 1.5) * (1.0 - exp(-max(0.0, l - 3.0) * .075)); f = 1.0 - (1.0 - clamp(f, 0.0, 1.0)) * (1.0 - clamp(m, 0.0, .85)); return mix(col, uFog.rgb + g * uSunCol * (.22 + .25 * uFogSun.x), f); }
"""
    fun toonFragment(defs: String) = HEAD + defs + COMMON + LIGHT + """
in vec3 vPos; in vec3 vN; in vec4 vCol; in vec2 vUv; in vec4 vSun; flat in vec3 vKind; out vec4 oCol;
uniform vec4 uPal[32]; uniform sampler2D uFace; uniform sampler2D uLeaf; uniform float uFaceOn; uniform vec4 uTint; uniform vec4 uRim; uniform float uFade; uniform float uFlat; uniform vec4 uHalo; uniform vec4 uTip; uniform vec2 uSheen;
void main() {
  int kind = int(vKind.y + .5); vec3 base = vCol.rgb; float glow = vKind.z / 255.0;
#ifdef LEAVES
  // Blades of grass are whole: they all point at the very middle of the picture of leaves.
  if (kind == 4 && abs(vUv.x - .5) + abs(vUv.y - .5) > .004) { vec4 q = texture(uLeaf, vUv); if (q.a < .42) discard; base *= .82 + .30 * q.r; }
#endif
#ifdef OUTLINE
  vec3 ink = base * base * vec3(.40,.32,.42); ink = mix(ink, vec3(.10,.07,.12), .30); oCol = vec4(haze(mix(ink, uTint.rgb, uTint.a), vPos), 0.0); return;
#else
  vec3 N = normalize(vN + vec3(1e-5, 2e-5, 1e-5)); vec3 V = normalize(uCam - vPos); if (!gl_FrontFacing && kind != 4) N = -N; float nl = dot(N, uSun); float ao = vCol.a;
  if (kind == 5 && uFaceOn > .5) { vec4 f = texture(uFace, vUv); base = base * (1.0 - f.a) + f.rgb; }
  if (kind == 2 && uTip.a + uSheen.x > 0.0) { float st = step(1.0 - uSheen.x * .45, fract(sin(floor(vUv.x * 7.0) * 41.7) * 43.1)); base = mix(base, uTip.rgb * (.62 + .5 * base.g / max(.05, max(base.r, max(base.g, base.b)))), clamp(smoothstep(.95 - uTip.a * .9, 1.12, vUv.y) * step(.001, uTip.a) + st * .85, 0.0, 1.0)); }
  vec3 paper = texture(uPaper, vPos.xz * .23 + vPos.y * .19).rgb; vec3 fine = texture(uPaper, vUv * 3.0 + vPos.xy * .9).rgb;
  if (kind == 0 || kind == 3) base *= .93 + .14 * fine.g;
  if (kind == 8) { base *= .86 + .28 * paper.r; base += (paper.g - .5) * vec3(.06,.05,-.02); }
  float sun = sunlight(vSun, nl); if (kind == 5) sun = mix(1.0, sun, .55); float w = kind == 1 || kind == 5 ? .16 : kind == 2 ? .05 : .07; float edge = kind == 4 ? -.12 : kind == 5 ? -.22 : kind == 1 ? -.08 : .06; float soft = kind == 8 ? .5 : 1.0;
  float lit = smoothstep(edge - w, edge + w, nl + (ao - 1.0) * .35) ; lit = mix(clamp(nl * .75 + .35, 0.0, 1.0), lit, soft); lit *= sun; float half1 = smoothstep(-.75, .35, nl) ;
  vec3 amb = mix(uLow, uSky, N.y * .5 + .5) * mix(.62, 1.0, ao); vec3 shade = base * amb * mix(uShade, vec3(1.0), half1 * .35); vec3 warm = base * (uSunCol + amb * .45);
  if (kind == 1 || kind == 5) shade = mix(shade, base * vec3(1.02,.83,.82) * (amb + uSunCol * .42), .75);
  vec3 col = mix(shade, warm, lit);
  if (kind == 1 || kind == 5) { float band = lit * (1.0 - smoothstep(.04, .30, nl)) ; col += base * vec3(.16,.03,.0) * band * uSunCol; }
  vec3 H = normalize(uSun + V);
  if (kind == 2) { float up = dot(N, normalize(vec3(0.0, 1.0, 0.0) + V * .35)); float wob = (fine.r - .5) * .22 + sin(vUv.x * 90.0) * .02; float ring = smoothstep(.10, .02, abs(up - .52 + wob)) * smoothstep(.0, .35, dot(N, V)); float ring2 = smoothstep(.055, .0, abs(up - .30 + wob * .7)) * .45; col += (ring + ring2) * (base * .75 + .16) * (.30 + .60 * lit) * uSunCol * uSheen.y; }
  if (kind == 3) { float sp = pow(max(0.0, dot(N, H)), 48.0); float ref = smoothstep(.35, .75, dot(reflect(-V, N), vec3(.2, .9, .3)) * .5 + .5); col = mix(col, col * 1.35 + uSky * .16, ref * .7); col += step(.35, sp) * .75 * uSunCol * sun; }
  if (kind == 6) { float f = pow(1.0 - max(0.0, dot(N, V)), 2.4); col = mix(col, uSky * 1.2 + base * .3, f * .7); col += smoothstep(.55, .75, pow(max(0.0, dot(N, H)), 60.0)) * uSunCol; }
  if (kind == 4) { float thru = pow(max(0.0, dot(-V, uSun)), 3.0) * .85 * sun; col += base * vec3(1.05, 1.1, .7) * uSunCol * thru; }
  float rim = pow(1.0 - max(0.0, dot(N, V)), kind == 8 ? 6.0 : 3.2); if (kind != 8 && kind != 4) col += rim * uRim.rgb * uRim.a * (.35 + .65 * smoothstep(-.3, .5, nl)) * mix(.35, 1.0, sun);
  for (int i = 0; i < 8; i++) { if (i >= uLamps) break; vec3 d = uLamp[i].xyz - vPos; float l = length(d); float a = clamp(1.0 - l / uLamp[i].w, 0.0, 1.0); if (a <= 0.0) continue; a *= a; vec3 L = d / max(l, 1e-3); float nd = dot(N, L); float q = kind == 8 || kind == 4 ? clamp(nd * .7 + .45, 0.0, 1.0) : smoothstep(-.15, .25, nd); vec3 lc = uLampCol[i].rgb * uLampCol[i].a * a; col += base * lc * q; if (kind != 8 && kind != 4) { float e = pow(1.0 - max(0.0, dot(N, V)), 3.0) * smoothstep(-.2, .6, dot(-V, L) + .4); col += lc * e * .55; } if (kind == 2 || kind == 3 || kind == 6) col += lc * pow(max(0.0, dot(N, normalize(L + V))), 36.0) * .8; }
  col = mix(col, vCol.rgb * 1.25 + .05, glow * .92); col = mix(col, uTint.rgb, uTint.a); if (kind != 5 || uFlat < .5) col = haze(col, vPos);
  if (uFade < .999) { float d = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056,.00583715)))); if (d > uFade) discard; }
  col = min(max(col, vec3(0.0)), vec3(4.0)); if (!(col.r + col.g + col.b >= 0.0)) col = base;
  oCol = vec4(col, clamp(glow * .9 + uHalo.a * rim, 0.0, 1.0));
#endif
}
"""
    fun shadowVertex(defs: String) = HEAD + defs + COMMON + PLACE + "uniform mat4 uVP; out vec2 vUv; flat out float vKind; void main() { vec3 p, n, s; place(p, n, s); vUv = aUv; vKind = float(aKind.y); gl_Position = uVP * vec4(p, 1.0); }"
    fun shadowFragment(defs: String) = HEAD + defs + "precision mediump float; in vec2 vUv; flat in float vKind; uniform sampler2D uLeaf;\nvoid main() {\n#ifdef LEAVES\n if (vKind > 3.5 && vKind < 4.5 && abs(vUv.x - .5) + abs(vUv.y - .5) > .004 && texture(uLeaf, vUv).a < .42) discard;\n#endif\n}"

    /** The sky, painted once into a picture all round and then only looked up: clouds with lit edges, stars, the moon, northern lights. */
    const val FULL = HEAD + "out vec2 vUv; void main() { vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0); vUv = p * .5 + .5; gl_Position = vec4(p, 0.9999, 1.0); }"
    const val SKY_PAINT = HEAD + """
precision highp float; in vec2 vUv; out vec4 oCol; uniform vec3 uTop; uniform vec3 uMid; uniform vec3 uEdge; uniform vec3 uSun; uniform vec3 uSunCol; uniform vec4 uCloud; uniform vec3 uCloudLit; uniform vec3 uCloudDark; uniform vec4 uNight;
float h(vec3 p) { p = fract(p * .3183099 + .1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
float n(vec3 x) { vec3 i = floor(x); vec3 f = fract(x); f = f*f*(3.0-2.0*f); return mix(mix(mix(h(i),h(i+vec3(1,0,0)),f.x),mix(h(i+vec3(0,1,0)),h(i+vec3(1,1,0)),f.x),f.y),mix(mix(h(i+vec3(0,0,1)),h(i+vec3(1,0,1)),f.x),mix(h(i+vec3(0,1,1)),h(i+vec3(1,1,1)),f.x),f.y),f.z); }
float fbm(vec3 p) { float a = .5, s = 0.0; for (int i = 0; i < 6; i++) { s += a * n(p); p = p * 2.03 + 7.1; a *= .5; } return s; }
float puff(vec3 d) { vec3 q = vec3(d.x, d.y * 2.1, d.z) * uCloud.z; float b = fbm(q + uCloud.w); float c = fbm(q * 2.6 + 3.0 + b); return b * .72 + c * .34; }
void main() {
  float yaw = vUv.x * 6.2831853, el = (vUv.y - .25) * 1.5707963 / .75; vec3 d = vec3(sin(yaw) * cos(el), sin(el), cos(yaw) * cos(el)); float y = max(0.0, d.y);
  vec3 col = mix(uEdge, uMid, smoothstep(0.0, .28, y)); col = mix(col, uTop, smoothstep(.18, .95, y)); float s = max(0.0, dot(d, uSun)); col += uSunCol * (pow(s, 12.0) * .22 + pow(s, 90.0) * .30);
  if (uNight.x > 0.0) { vec3 g = d * 150.0; vec3 c = floor(g); float r = h(c + 3.3); float st = smoothstep(.985, 1.0, r) * smoothstep(.75, .0, length(fract(g) - .5) * 2.0) * (.4 + .6 * h(c)); vec3 g2 = d * 60.0; vec3 c2 = floor(g2); st += smoothstep(.988, 1.0, h(c2 + 9.1)) * smoothstep(.5, .0, length(fract(g2) - .5) * 2.0) * 1.6; col += st * uNight.x * vec3(.92,.95,1.0) * smoothstep(0.0, .25, d.y); float milk = pow(fbm(d * 3.0 + 4.0), 3.0) * smoothstep(.35, .0, abs(dot(d, normalize(vec3(.6,.35,-.7))))); col += milk * uNight.x * vec3(.40,.38,.75); }
  if (uNight.y > 0.0) { float a = 0.0; vec3 ac = vec3(0.0); for (int i = 0; i < 3; i++) { float fi = float(i); float base = .10 + .10 * fi + .08 * sin(yaw * (2.0 + fi) + fi * 2.0) + .05 * sin(yaw * 5.0 + fi); float k = (d.y - base) / (.36 + .1 * fi); float c = step(0.0, k) * exp(-k * 3.4) * (.55 + .45 * n(vec3(yaw * 26.0, fi * 7.0, 0.0))) * smoothstep(.15, .6, n(vec3(yaw * 1.4 + fi * 3.0, 2.0, fi))); a += c; ac += c * mix(vec3(.25,1.0,.62), vec3(.55,.32,1.0), clamp(k * 1.5, 0.0, 1.0)); } col += ac * uNight.y * smoothstep(0.0,.12,d.y); }
  float c = puff(d); float cover = 1.0 - uCloud.x; float body = smoothstep(cover, cover + .10, c) * smoothstep(-.02, .10, d.y); if (body > 0.0) { float c2 = puff(normalize(d + uSun * .10 + vec3(0.,.05,0.))); float li = clamp((c - c2) * 5.0 + .52, 0.0, 1.0); li = mix(li, smoothstep(.40, .60, li), .55); vec3 cc = mix(uCloudDark, uCloudLit, li); cc += uSunCol * pow(s, 8.0) * .35; col = mix(col, cc, body * uCloud.y); }
  if (uNight.z > 0.0) { float m = acos(clamp(dot(d, uSun), -1.0, 1.0)); float r = uNight.w; float disc = smoothstep(r, r * .96, m); vec3 t = normalize(cross(uSun, vec3(0.,1.,0.))); vec3 b = cross(t, uSun); vec2 q = vec2(dot(d, t), dot(d, b)) / r; float cr = 0.0; cr += smoothstep(.30,.24,length(q-vec2(.25,.30))); cr += smoothstep(.20,.15,length(q-vec2(-.35,.05))); cr += smoothstep(.24,.19,length(q-vec2(.05,-.38))); cr += smoothstep(.13,.09,length(q-vec2(-.15,.50))); col = mix(col, mix(vec3(1.0,.965,.84), vec3(.86,.80,.66), clamp(cr,0.,1.)), disc * uNight.z); col += vec3(.62,.70,1.0) * uNight.z * (exp(-max(0.0, m - r) * 7.0) * .30 + exp(-max(0.0, m - r) * 26.0) * .30) * (1.0 - disc); }
  else { float m = acos(clamp(s, -1.0, 1.0)); col = mix(col, vec3(1.0,.985,.90), smoothstep(.052, .046, m) * step(.02, uSunCol.r)); }
  oCol = vec4(col, 1.0);
}
"""
    const val SKY = HEAD + """
precision highp float; in vec2 vUv; out vec4 oCol; uniform mat4 uInv; uniform sampler2D uPic; uniform float uTurn; uniform vec4 uFog;
void main() { vec4 a = uInv * vec4(vUv * 2.0 - 1.0, 1.0, 1.0); vec3 d = normalize(a.xyz / a.w); float yaw = atan(d.x, d.z) + uTurn; float el = asin(clamp(d.y, -1.0, 1.0)); vec2 uv = vec2(yaw / 6.2831853, el / 1.5707963 * .75 + .25); vec3 c = textureLod(uPic, vec2(uv.x, max(uv.y, .245)), 0.0).rgb; c = mix(uFog.rgb, c, smoothstep(-.02, .10, d.y)); oCol = vec4(c, 0.0); }
"""
    /** Water: slow painted waves with light on their backs and foam where it meets the land. */
    const val WATER_V = HEAD + "precision highp float; layout(location=0) in vec3 aPos; layout(location=3) in vec4 aCol; uniform mat4 uVP; uniform mat4 uModel; uniform float uTime; out vec3 vPos; out vec4 vCol; void main() { vec3 p = (uModel * vec4(aPos, 1.0)).xyz; p.y += (sin(p.x * .7 + uTime * 1.1) + sin(p.z * .9 + uTime * .8 + p.x * .3)) * .025 * (1.0 - aCol.a); vPos = p; vCol = aCol; gl_Position = uVP * vec4(p, 1.0); }"
    val WATER_F = HEAD + COMMON + LIGHT + """
in vec3 vPos; in vec4 vCol; out vec4 oCol; uniform vec4 uDeep; uniform vec4 uShallow; uniform vec4 uRip[6];
float wv(vec2 p) { return texture(uPaper, p).r * .6 + texture(uPaper, p * 2.3 + .4).g * .4; }
void main() { vec2 q = vPos.xz * .06; float t = uTime * .012; float a = wv(q + vec2(t, t * .6)); float b = wv(q * 1.3 - vec2(t * .8, t)); vec2 rip = vec2(0.0); float crest = 0.0; for (int i = 0; i < 6; i++) { float age = uTime - uRip[i].z; if (uRip[i].w <= 0.0 || age < 0.0 || age > 3.0) continue; vec2 e = vPos.xz - uRip[i].xy; float r = length(e); float q = r - age * 1.25; float w = exp(-q * q * 26.0) * exp(-age * 1.5) * uRip[i].w; rip += e / max(r, .02) * w * cos(q * 24.0); crest += w * smoothstep(.55, 1.0, cos(q * 24.0)); }
 vec3 N = normalize(vec3((a - .5) * .9 + rip.x * 1.6, 1.0, (b - .5) * .9 + rip.y * 1.6)); vec3 V = normalize(uCam - vPos); float f = pow(1.0 - max(0.0, dot(N, V)), 3.0); float shore = vCol.a; vec3 col = mix(uDeep.rgb, uShallow.rgb, clamp(shore + (a - .5) * .5, 0.0, 1.0)); vec3 sky = mix(uFog.rgb, uSky, .5); col = mix(col, sky * 1.05, f * .65); float line = smoothstep(.62, .66, a * .55 + b * .55); col += line * .13; float sp = smoothstep(.972, .985, dot(reflect(-V, N), uSun)); col += sp * uSunCol * 1.2; float foam = smoothstep(.72, .80, shore + sin(uTime * .9 + a * 9.0) * .06 + (b - .5) * .35); col = mix(col, vec3(1.0), clamp(foam * .85 + crest * .6, 0.0, 1.0)); for (int i = 0; i < 8; i++) { if (i >= uLamps) break; vec3 L = uLamp[i].xyz - vPos; float l = length(L); float at = clamp(1.0 - l / (uLamp[i].w * 1.6), 0.0, 1.0); col += uLampCol[i].rgb * uLampCol[i].a * at * (.10 + .9 * pow(max(0.0, dot(reflect(-V, N), L / max(l, 1e-3))), 24.0)); } oCol = vec4(haze(col, vPos), sp * .8); }
"""
    /** Everything small and quick: sparks, dust, petals, rain, light, and the trails of blades. */
    const val SPARK_V = HEAD + """
precision highp float; layout(location=0) in vec4 aCorner; layout(location=7) in vec4 iPlace; layout(location=8) in vec4 iCol; layout(location=9) in vec4 iMore; uniform mat4 uVP; uniform vec3 uRight; uniform vec3 uUp; uniform vec3 uCam; out vec2 vUv; out vec4 vCol; flat out float vKind;
void main() { vec2 c = aCorner.xy; vKind = iMore.w; float a = iMore.x; vec2 q = vec2(c.x * cos(a) - c.y * sin(a), c.x * sin(a) + c.y * cos(a)); vec3 p; if (iMore.y != 0.0 || iMore.z != 0.0) { vec3 u = uRight * iMore.y + uUp * iMore.z; float l = length(u); u /= max(l, 1e-4); vec3 v = normalize(cross(u, uCam - iPlace.xyz)); p = iPlace.xyz + u * c.y * max(l, iPlace.w) + v * c.x * iPlace.w; } else p = iPlace.xyz + (uRight * q.x + uUp * q.y) * iPlace.w; vUv = c; vCol = iCol; gl_Position = uVP * vec4(p, 1.0); }
"""
    const val SPARK_F = HEAD + """
precision highp float; in vec2 vUv; in vec4 vCol; flat in float vKind; out vec4 oCol;
float starShape(vec2 p, float n, float m) { float a = atan(p.x, p.y); float s = 3.14159265 / n; a = mod(a + s, 2.0 * s) - s; return length(p) * cos(a) / (1.0 - m * abs(a) / s); }
void main() { float r = length(vUv); int k = int(vKind + .5); float a = 0.0; vec3 c = vCol.rgb; float add = 1.0;
  if (k == 0) { a = exp(-r * r * 4.5) * smoothstep(1.0, .7, r); c = mix(c, vec3(1.0), exp(-r * r * 22.0)); }
  else if (k == 1) { a = smoothstep(1.0, .55, r); a *= .75; c *= .88 + .24 * smoothstep(-.6, .6, vUv.y); add = 0.0; }
  else if (k == 2) { a = smoothstep(1.0, .0, abs(vUv.x)) * smoothstep(1.0, .2, abs(vUv.y)); c = mix(c, vec3(1.0), smoothstep(.45, .0, abs(vUv.x))); }
  else if (k == 3) { float s = starShape(vUv, 5.0, .52); a = smoothstep(.62, .56, s); c = mix(c, vec3(1.0,1.0,.9), smoothstep(.5, .1, s)); add = .35; }
  else if (k == 4) { vec2 q = vec2(vUv.x * 1.15, vUv.y * 1.1 + .12 - sqrt(abs(vUv.x)) * .55); float s = length(q); a = smoothstep(.72, .66, s); c = mix(c, vec3(1.0), smoothstep(.35,.2,length(vUv - vec2(-.25,.25))) * .6); add = 0.0; }
  else if (k == 5) { a = smoothstep(1.0, .92, r) - smoothstep(.80, .60, r) * .85; c = mix(c, vec3(1.0), smoothstep(.35, .12, length(vUv - vec2(-.38,.42)))); add = 0.0; }
  else if (k == 6) { vec2 q = vec2(vUv.x * 1.9, vUv.y); float s = length(q + vec2(q.y * q.y * .35, 0.0)); a = smoothstep(.98, .90, s); c *= .84 + .3 * smoothstep(-.7, .7, vUv.y + vUv.x); add = 0.0; }
  else if (k == 7) { a = smoothstep(1.0, .94, r) - smoothstep(.90, .70, r); a = clamp(a, 0.0, 1.0); }
  else if (k == 8) { float s = starShape(vUv, 4.0, .86); a = smoothstep(.5, .0, s); c = mix(c, vec3(1.0), smoothstep(.25,.0,s)); }
  else if (k == 9) { float an = atan(vUv.y, vUv.x); float arm = abs(cos(an * 3.0)); a = smoothstep(.93, 1.0, arm + (1.0 - r) * .10) * smoothstep(1.0, .9, r) + smoothstep(.25,.18,r); a = clamp(a,0.,1.); add = .2; }
  a *= vCol.a; if (a < .003) discard; oCol = vec4(c * a, a * (1.0 - add)); }
"""
    const val RIBBON_V = HEAD + "precision highp float; layout(location=0) in vec3 aPos; layout(location=3) in vec4 aCol; layout(location=4) in vec2 aUv; uniform mat4 uVP; out vec4 vCol; out vec2 vUv; void main() { vCol = aCol; vUv = aUv; gl_Position = uVP * vec4(aPos, 1.0); }"
    const val RIBBON_F = HEAD + "precision highp float; in vec4 vCol; in vec2 vUv; out vec4 oCol; void main() { float k = vUv.x; float e = vUv.y; float a = k * k * smoothstep(0.0, .55, e) * smoothstep(1.02, .90, e) * (.25 + .75 * e * e); vec3 c = mix(vCol.rgb, vec3(1.0), smoothstep(.72, .96, e) * k); a *= vCol.a * .85; oCol = vec4(c * a, a * .55); }"
    /** Bright things bleed a little light, then the colours are set for the hour. */
    const val BRIGHT = HEAD + "precision highp float; in vec2 vUv; out vec4 oCol; uniform sampler2D uPic; uniform vec2 uStep; void main() { vec4 s = vec4(0.0); for (int i = 0; i < 4; i++) { vec4 c = texture(uPic, vUv + uStep * vec2(i % 2 == 0 ? -1.0 : 1.0, i < 2 ? -1.0 : 1.0)); float l = max(c.r, max(c.g, c.b)); c = clamp(c, 0.0, 4.0); s.rgb += c.rgb * (c.a * 1.1 + smoothstep(.94, 1.35, l) * .45); } oCol = vec4(s.rgb * .25, 1.0); }"
    const val BLUR = HEAD + "precision highp float; in vec2 vUv; out vec4 oCol; uniform sampler2D uPic; uniform vec2 uStep; void main() { vec3 c = texture(uPic, vUv).rgb * .227; c += (texture(uPic, vUv + uStep * 1.385).rgb + texture(uPic, vUv - uStep * 1.385).rgb) * .316; c += (texture(uPic, vUv + uStep * 3.231).rgb + texture(uPic, vUv - uStep * 3.231).rgb) * .0703; oCol = vec4(c, 1.0); }"
    /** The picture once more, softly: twelve looks round each dot, for what lies out of focus. */
    const val SOFT = HEAD + "precision highp float; in vec2 vUv; out vec4 oCol; uniform sampler2D uPic; uniform vec2 uStep; void main() { vec3 c = texture(uPic, vUv).rgb; float w = 1.0; for (int i = 0; i < 12; i++) { float a = float(i) * 2.399963; float r = sqrt((float(i) + .7) / 12.0); vec3 s = min(texture(uPic, vUv + vec2(cos(a), sin(a)) * r * uStep).rgb, vec3(2.6)); float k = 1.0 + 1.6 * smoothstep(.75, 1.5, max(s.r, max(s.g, s.b))); c += s * k; w += k; } oCol = vec4(c / w, 1.0); }"
    /** Beams: from every dot towards the sun, counting how much open sky lies on the way. */
    const val BEAMS = HEAD + "precision highp float; in vec2 vUv; out vec4 oCol; uniform sampler2D uPic; uniform highp sampler2D uDepth; uniform vec4 uAt; void main() { vec2 d = (uAt.xy - vUv) / 22.0; float j = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056,.00583715)))); vec2 p = vUv + d * j; float s = 0.0; float k = 1.0; for (int i = 0; i < 22; i++) { float open = step(.99999, texture(uDepth, p).r); vec3 c = texture(uPic, p).rgb; s += open * k * smoothstep(.35, 1.1, dot(c, vec3(.299,.587,.114))) * smoothstep(1.1, .1, length((p - uAt.xy) * vec2(uAt.z, 1.0))); k *= .945; p += d; } oCol = vec4(vec3(s / 13.0), 1.0); }"
    const val FINISH = HEAD + """
precision highp float; in vec2 vUv; out vec4 oCol; uniform sampler2D uPic; uniform sampler2D uGlow; uniform sampler2D uGlow2; uniform sampler2D uPaper; uniform sampler2D uSoft; uniform sampler2D uBeams; uniform highp sampler2D uDepth; uniform vec4 uGrade; uniform vec3 uFlash; uniform float uFlashK; uniform vec4 uBlurDir; uniform float uDark; uniform float uAlone; uniform vec4 uFocus; uniform vec4 uBeam; uniform vec3 uCool; uniform vec3 uWarm;
float far(float z) { return 62.4 / (260.12 - (z * 2.0 - 1.0) * 259.88); }
void main() { vec2 uv = vUv; vec3 c = texture(uPic, uv).rgb; if (uBlurDir.z > 0.0) { vec2 d = (uv - uBlurDir.xy) * uBlurDir.z; c *= .4; for (int i = 1; i < 5; i++) c += texture(uPic, uv - d * float(i) * .25).rgb * .15; }
  if (uFocus.y > 0.0) { float z = far(texture(uDepth, uv).r); float o = z > uFocus.x ? smoothstep(uFocus.z, uFocus.z * 5.0, z - uFocus.x) * uFocus.y : smoothstep(uFocus.z * .55, uFocus.z * 1.6, uFocus.x - z) * uFocus.y * .8; c = mix(c, texture(uSoft, uv).rgb, clamp(o, 0.0, 1.0)); }
  if (uBeam.a > 0.0) c += texture(uBeams, uv).r * uBeam.rgb * uBeam.a;
  c += texture(uGlow, uv).rgb * uGrade.x + texture(uGlow2, uv).rgb * uGrade.x * .8; float l = dot(c, vec3(.299,.587,.114)); c = mix(vec3(l), c, uGrade.y); c = mix(c * uCool, c * uWarm, smoothstep(.10, .85, l));
  // A shoulder like film: light things keep their colour, dark ones a little depth.
  c = c / (1.0 + max(0.0, l - .72) * .55); c = mix(c, c * c * (3.0 - 2.0 * min(c, vec3(1.0))), .22); vec2 q = uv - .5; c *= 1.0 - dot(q, q) * uGrade.z; c *= .985 + .03 * texture(uPaper, uv * 3.1).b; c *= 1.0 - uDark; c = mix(c, uFlash, uFlashK); if (uAlone > .5) { float a = texture(uDepth, uv).r < .99999 ? 1.0 : clamp(max(c.r, max(c.g, c.b)) * 1.1, 0.0, 1.0); oCol = vec4(clamp(c, 0.0, a), a); } else oCol = vec4(c, 1.0); }
"""
}
