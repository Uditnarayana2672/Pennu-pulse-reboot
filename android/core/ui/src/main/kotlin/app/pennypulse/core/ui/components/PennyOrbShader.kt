package app.pennypulse.core.ui.components

/**
 * The fragment shader of "Penny AI CFO mark" (Udit's design file, 30 Nov 2026), ported from its GLSL to AGSL. The differences are
 * only AGSL's: y runs downwards, so it is turned over first; the picture is read in its own pixels; and `smoothstep` is never given
 * its edges backwards. One fault of the original is fixed: the angle at the exact centre has no value, which left a bright pixel.
 */
internal const val ORB_SHADER = """
uniform float2 uRes;
uniform float uClock, uT, uForm, uListen, uThink, uLevel, uThinkT, uVortex, uDark, uRecolor, uTexSize;
uniform float3 uDeep, uMid, uVein, uBase, uAura, uLight;
uniform shader uTex;

const float PI = 3.14159265;
const float SPAN = 0.72;

float2x2 rot(float a) { float c = cos(a); float s = sin(a); return float2x2(c, -s, s, c); }
float hash(float n) { return fract(sin(n) * 43758.5453123); }
float hash2(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123); }
float vnoise(float2 p) {
  float2 i = floor(p); float2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash2(i), hash2(i + float2(1.0, 0.0)), f.x), mix(hash2(i + float2(0.0, 1.0)), hash2(i + float2(1.0, 1.0)), f.x), f.y);
}
float fbm(float2 p) {
  float s = 0.0; float a = 0.5;
  for (int i = 0; i < 4; i++) { s += a * vnoise(p); p = rot(0.6) * p * 2.03 + 3.1; a *= 0.5; }
  return s;
}
float easeOut(float x) { x = clamp(x, 0.0, 1.0); return 1.0 - (1.0 - x) * (1.0 - x) * (1.0 - x); }
float lum(float3 c) { return dot(c, float3(0.3, 0.55, 0.15)); }
float jade(float3 c) { return smoothstep(-0.04, 0.16, c.g - c.b * 0.8 - c.r * 0.2); }

float bodyScale() {
  float s = easeOut((uForm - 0.15) / 0.75);
  return s + 0.05 * sin(clamp((uForm - 0.7) / 0.3, 0.0, 1.0) * PI);
}

float3 recolor(float3 c) {
  float L = lum(c); float k = jade(c);
  float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
  float3 m = mix(mix(uDeep, uMid, smoothstep(0.02, 0.4, L)), mix(uVein, uBase, smoothstep(0.3, 0.75, L)), k);
  m = mix(m, uLight * (0.75 + 0.25 * L), smoothstep(0.45, 0.85, L) * (1.0 - smoothstep(0.12, 0.35, sat)));
  m = mix(m, m + (L - lum(m)), 0.6);
  return mix(m, c, smoothstep(0.82, 0.96, L));
}

float4 body(float2 uv, float S) {
  float t = uT;
  float2 p = uv / max(S, 0.001);
  float r = length(p);
  p /= 1.0 + 0.012 * sin(t * 1.1) + 0.03 * uListen * uLevel;
  p = rot(0.035 * sin(t * 0.37)) * p;
  float tw = uThink * (1.0 - smoothstep(0.0, 0.34, r));
  p = rot(tw * (1.15 * sin(uThinkT * 0.9) + 0.35 * sin(uThinkT * 2.3))) * p;
  p += float2(sin(p.y * 9.0 + t * 1.3) + sin(p.y * 5.0 - t * 0.8 + p.x * 3.0),
              cos(p.x * 8.0 - t * 1.1) + sin(p.x * 4.0 + t * 0.7 - p.y * 2.0)) * 0.0045 * (1.0 + 0.6 * uListen);
  float2 rc = p - float2(0.12, -0.14);
  p += normalize(rc + 0.0001) * 0.0035 * sin(length(rc) * 48.0 - uClock * 8.0) * uListen * (0.4 + 0.6 * uLevel)
       * smoothstep(0.0, 0.08, length(rc));
  float2 tuv = p / SPAN + 0.5; tuv.y = 1.0 - tuv.y;
  float4 tx = uTex.eval(tuv * uTexSize);
  if (tuv.x < 0.0 || tuv.y < 0.0 || tuv.x > 1.0 || tuv.y > 1.0) { tx = float4(0.0); }
  float3 src = tx.rgb / max(tx.a, 0.001);
  float3 c = mix(src, recolor(src), uRecolor);
  float L = lum(src); float k = jade(src);
  float3 glowC = mix(uBase, uLight, 0.25);
  float band = dot(p, normalize(float2(0.8, 0.6))) - (fract(uClock * 0.07) * 1.1 - 0.55);
  c += float3(1.0) * exp(-band * band * 110.0) * 0.10 * (0.25 + L);
  c += glowC * k * uListen * (0.18 + 0.5 * uLevel);
  for (int i = 0; i < 3; i++) {
    float a = uClock * (2.2 + 0.4 * float(i)) + float(i) * 2.1;
    float2 sp = float2(cos(a) * 0.17, 0.1 + sin(a) * 0.1);
    float2 dd = p - sp;
    c += float3(1.0) * exp(-dot(dd, dd) * 1400.0) * 0.55 * uListen;
  }
  if (uThink > 0.001) {
    float3 pc = mix(uBase, uLight, 0.5);
    for (int i = 0; i < 22; i++) {
      float fi = float(i);
      float h1 = hash(fi * 7.1 + 2.0); float h2 = hash(fi * 3.3 + 5.0);
      float ri = 0.04 + 0.2 * h2;
      float a = uVortex * (1.1 + (1.0 - ri * 4.0) * 1.2) + h1 * 6.2832;
      float2 P = float2(cos(a) * ri, sin(a) * ri * 0.85 + 0.02 * sin(uThinkT * 1.3 + fi));
      float d = length(p - P);
      float tw2 = 0.55 + 0.45 * sin(uThinkT * (4.0 + 5.0 * h2) + fi * 2.0);
      c += pc * uThink * tw2 * 0.000035 / (d * d + 0.00002);
    }
    c *= 1.0 + 0.08 * uThink;
  }
  return float4(c * tx.a, tx.a);
}

half4 main(float2 fragCoord) {
  float2 uv = (fragCoord - 0.5 * uRes) / uRes.y;
  uv.y = -uv.y;
  float S = bodyScale();
  float Rs = 0.3 * max(S, 0.0);
  float dist = length(uv);
  float3 col = float3(0.0); float alpha = 0.0;

  float fogA = 0.0; float3 fogC = float3(0.0);
  if (uForm < 1.0) {
    float e = easeOut(uForm);
    float fa = 1.0 - smoothstep(0.45, 1.0, uForm);
    float2 p = rot(2.4 * (1.0 - e) / (dist + 0.15) + uClock * 2.0) * uv;
    float n = fbm(p * 4.5 + float2(0.0, uClock * 0.6));
    float mask = 1.0 - smoothstep(0.0, mix(0.48, 0.22, e), dist);
    fogA = (0.25 + 0.75 * smoothstep(0.3, 0.75, n)) * mask * fa * smoothstep(0.0, 0.06, uForm + 0.03);
    fogC = mix(uMid * 1.2 + uDeep, mix(uVein, uLight, 0.35), smoothstep(0.45, 0.85, n));
    col = fogC * fogA; alpha = fogA;
  }

  if (S > 0.01) {
    float4 b = body(uv, S);
    if (uForm < 1.0) {
      float n = fbm(uv * 6.0 + float2(uClock * 0.4, 0.0));
      float prog = easeOut((uForm - 0.1) / 0.75) * 1.45;
      b *= smoothstep(-0.08, 0.06, prog - (dist / 0.32 + 0.45 * (n - 0.5)));
    }
    col = col * (1.0 - b.a) + b.rgb; alpha = alpha * (1.0 - b.a) + b.a;
  }

  col = mix(col, fogC * fogA, fogA * 0.45 * (1.0 - alpha * 0.3));

  float3 g = float3(0.0);
  float outside = max(dist - Rs * 0.96, 0.0);
  float aura = exp(-outside * 20.0) * step(0.01, S);
  g += uVein * 0.05 * aura * mix(0.3, 1.0, uDark);
  float lowerDir = clamp(0.5 - 0.5 * uv.y / max(dist, 0.001), 0.0, 1.0);
  g += mix(uVein, uBase, uDark) * aura * uListen * (0.18 + 0.42 * uLevel) * (0.25 + 0.75 * lowerDir);
  float th = atan(uv.y, uv.x + 0.00001);
  float am = 0.6 + 0.4 * sin(th * 2.0 - uThinkT * 1.6);
  float3 ac = mix(uVein, uAura, 0.5 + 0.5 * sin(th - uThinkT));
  g += ac * exp(-outside * 11.0) * uThink * 0.36 * am * step(0.01, S);
  if (uListen > 0.001) {
    float3 rc = mix(mix(uMid, uVein, 0.6), mix(uBase, uLight, 0.3), uDark);
    for (int k = 0; k < 3; k++) {
      float ph = fract(uClock * 0.6 + float(k) / 3.0);
      float rr = Rs * 1.1 + ph * 0.12;
      float w = 0.003 + 0.004 * ph;
      float ring = exp(-(dist - rr) * (dist - rr) / (w * w));
      g += rc * ring * pow(1.0 - ph, 1.6) * smoothstep(0.0, 0.22, ph) * uListen * (0.3 + 0.7 * uLevel) * 0.75;
    }
  }
  if (uForm < 1.0) {
    for (int i = 0; i < 30; i++) {
      float fi = float(i);
      float h1 = hash(fi * 1.31 + 0.1); float h2 = hash(fi * 2.17 + 0.7); float h3 = hash(fi * 3.7 + 1.3);
      float pr = clamp((uForm - h3 * 0.35) / 0.6, 0.0, 1.0);
      float ep = pr * pr * (3.0 - 2.0 * pr);
      float rad = (0.2 + 0.3 * h2) * (1.0 - ep);
      float a = h1 * 6.2832 + ep * 3.5 + uClock * 0.8;
      float2 pp = float2(cos(a), sin(a)) * rad;
      float life = smoothstep(0.0, 0.08, uForm) * (1.0 - smoothstep(0.75, 1.0, pr));
      float tw = 0.6 + 0.4 * sin(uClock * (12.0 + 20.0 * h2) + fi);
      float d = length(uv - pp);
      g += mix(uVein, uLight, uDark) * life * tw * 0.00005 / (d * d + 0.00003);
    }
  }
  col += g * (1.0 - alpha * 0.6);
  alpha = max(alpha, clamp(max(g.r, max(g.g, g.b)), 0.0, 1.0));
  col = clamp(col, 0.0, 1.0);
  col = min(col, float3(alpha));
  return half4(col, alpha);
}
"""
