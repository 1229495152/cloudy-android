package com.cloudy.music.ui

import com.cloudy.music.BackdropStyle

/**
 * Cloudy 的播放页背景着色器（原项目 internal/app/backdrop*.go 的 MyGo 着色器源码），
 * 机械翻译成 AGSL（Android RuntimeShader，API 33+）。算法、常量、注释都照搬原样，
 * 只改了语法：func X(a T) R → R X(T a)；:= → 带类型声明；vecN → floatN；rectSize() → Size。
 */
object Shaders {
    const val FOG = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 Fog;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float2 p = pos / size.y * 2.4;
	float t = Time;
	float2 rise = float2(0, t*0.1);
	float2 q = float2(fbm(p+rise+float2(0, t*0.04)), fbm(p+rise+float2(5.2, 1.3)-float2(t*0.05, 0)));
	float f = fbm(p + rise + 0.9*q);
	// Broad banks of it, and the puffs within them.
	float bank = fbm(p*0.45 + rise*0.6 + float2(3.7, 0));
	float cloud = smoothstep(0.3-0.06*Bass, 0.78, f) * (0.45 + 0.75*smoothstep(0.3, 0.65, bank));
	// Thickest a little above the middle.
	float m = smoothstep(-0.1, 0.4, uv.y) * (1.0 - 0.5*smoothstep(0.65, 1.0, uv.y));
	float3 c = mix(Deep.rgb, Fog.rgb, min(cloud*m*(0.85+0.35*Bass), 1.0));
	// A broad glow behind it all, darker at the corners.
	float g = length((uv - float2(0.5, 0.42)) * float2(1.0, 1.25));
	c *= 1.08 - 0.45*smoothstep(0.2, 0.85, g);
	// Specks of dust, rising with the fog, each glinting in its own time.
	float cell = size.y / 22;
	float2 sp = (pos + float2(0, t*cell*0.9)) / cell;
	float2 id = floor(sp);
	float h = hash(id + float2(3.1, 7.7));
	if (h > 0.93) {
		float2 at = float2(hash(id+float2(1.3, 2.9)), hash(id+float2(8.1, 4.3)))*0.8 + 0.1;
		float d = length((fract(sp)-at)*cell) / max(cell*0.05, 0.7);
		float glint = 0.5 + 0.5*sin(t*(1.5+2.0*h)+h*40.0);
		c += float3(0.75, 0.82, 1.0) * exp(-d*d) * glint * (0.25 + 0.3*m);
	}
	return float4(c, 1);
}
"""

    const val SILK = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float High;
uniform float4 Deep;
uniform float4 C1;
uniform float4 C2;
uniform float4 C3;
uniform float4 C4;
// Pointer is where the pointer is, in heights of the picture from its
// middle, up positive, and how hard it stirs; Pull, how it goes.
uniform float4 Pointer;
uniform float2 Pull;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float2 slope(float2 p) {
	float2 q = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
	return -1.0 + 2.0*fract(sin(q)*43758.5453);
}

// wave is gradient noise, of -0.5 to 0.5 or so, smooth in its slope.
float wave(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * f * (f*(f*6.0-15.0) + 10.0);
	float a = dot(slope(i), f);
	float b = dot(slope(i+float2(1, 0)), f-float2(1, 0));
	float c = dot(slope(i+float2(0, 1)), f-float2(0, 1));
	float d = dot(slope(i+float2(1, 1)), f-float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// folds is wave of four octaves, each turned from the last.
float folds(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 4; i++) {
		v += amp * wave(p);
		p = float2(0.8*p.x+0.6*p.y, -0.6*p.x+0.8*p.y)*2.03 + 11.7;
		amp *= 0.5;
	}
	return v;
}

// strands takes p, a place in heights of the picture from its middle, to
// where it lies along the silk: stirred by the pointer, which turns what
// is near it about itself and draws it along after it, and then into long
// strands, slanting up to the right.
float2 strands(float2 p) {
	float2 d = p - Pointer.xy;
	float g = exp(-dot(d, d)*7.0) * Pointer.z;
	p += float2(-d.y, d.x)*g*0.9 + Pull*g*0.35;
	return float2(0.878*p.x+0.479*p.y, -0.479*p.x+0.878*p.y) * float2(0.26, 0.9);
}

// band is a fold of a color: light along the crests of a sine, the
// sharper the narrower.
float band(float x, float sharp) {
	return pow(0.5+0.5*sin(x), sharp);
}
float4 silkField(float2 p, float t) {
	float2 s = strands(p);
	float2 q = float2(folds(s*1.1+float2(0, t*0.11)), folds(s*1.1+float2(4.7, 1.9-t*0.09)));
	float2 sr = s*1.2 + q*1.5;
	float2 r = float2(folds(sr+float2(1.7, 9.2)+t*0.06), folds(sr+float2(8.3, 2.8)-t*0.05));
	return float4(q, r);
}
float4 main(float2 pos) {
	float2 size = Size;
	float px = 1.0 / size.y;
	float2 p = float2(pos.x-0.5*size.x, 0.5*size.y-pos.y) * px;
	float t = Time;
	float2 s = strands(p);
	float4 fld = silkField(p, t);
	float2 q = fld.xy;
	float2 r = fld.zw;
	float f = folds(s + r*1.7 + float2(t*0.03, 0));
	float ph = f*1.5 + r.x*0.8 + q.y*0.4;
	// Where each color lies, and its folds across it. The music makes
	// them fuller, not other: the folds keep their shape.
	float m1 = smoothstep(-0.22, 0.14, q.x);
	float m2 = smoothstep(-0.16, 0.2, q.y);
	float m3 = smoothstep(-0.1, 0.22, r.y);
	float m4 = smoothstep(0.0, 0.26, r.x-q.x);
	float swell = 0.92 + 0.14*Bass;
	float3 c = Deep.rgb;
	c = mix(c, C1.rgb, band(ph*6.0, 2.6)*m1*0.92*swell);
	c = mix(c, C2.rgb, band(ph*5.0+2.1, 3.4)*m2*0.85*swell);
	c = mix(c, C3.rgb, band(ph*9.0+4.0, 8.0)*m3*0.8*swell);
	c = mix(c, C4.rgb, band(ph*15.0+1.0, 18.0)*m4*0.9);
	// The sheen: the field's slope as a surface's, lit from above. The
	// finest folds' slope is taken a pixel across and a pixel up, the GPU's
	// own (dfdx) being one for each square of four pixels, which shows as
	// steps along a highlight; the broad warps' is smooth enough for it.
	float4 fldDx = silkField(p + float2(px, 0), t);
	float4 fldDy = silkField(p + float2(0, px), t);
	float2 rx = r + (fldDx.zw - r);
	float2 ry = r - (fldDy.zw - r);
	float fx = folds(strands(p+float2(px, 0)) + rx*1.7 + float2(t*0.03, 0));
	float fy = folds(strands(p+float2(0, px)) + ry*1.7 + float2(t*0.03, 0));
	float broad = r.x*0.8 + q.y*0.4;
	float broadDx = (fldDx.zw.x*0.8 + fldDx.y*0.4) - broad;
	float broadDy = (fldDy.zw.x*0.8 + fldDy.y*0.4) - broad;
	float2 gr = float2((fx-f)*1.5+broadDx, (fy-f)*1.5-broadDy) * size.y * 0.045;
	float3 n = normalize(float3(-gr, 1.0));
	float lit = dot(n, normalize(float3(0.35, 0.55, 0.76)));
	c *= 0.7 + 0.42*lit;
	float spec = pow(max(dot(n, normalize(float3(0.2, 0.4, 0.9))), 0.0), 40.0);
	c += spec * 0.1 * (1.0 + 0.8*High) * (0.5 + C4.rgb);
	// Darker toward the corners.
	float2 vc = pos/size - 0.5;
	c *= 1.0 - 0.3*dot(vc, vc);
	c += (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val BOKEH = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}

uniform float4 Lights[28];
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float aspect = size.x / size.y;
	float2 p = float2(uv.x*aspect, uv.y);
	float t = Time;
	// The lamp, and how near it each place is.
	float2 lamp = float2(0.14*aspect, 0.04);
	float glow = exp(-dot(p-lamp, p-lamp) * 1.5);
	float3 c = Deep.rgb * (1.15 - 0.45*uv.y);
	c += A.rgb * glow * (0.11 + 0.04*Bass);
	c += C.rgb * glow * glow * (0.035 + 0.015*Bass);
	// The haze, billowing as the fog does, brightest in the lamp's light.
	float2 fp = p * 1.7;
	float2 rise = float2(t*0.012, t*0.03);
	float q = fbm(fp + rise + float2(0, t*0.02));
	float haze = smoothstep(0.32, 0.8, fbm(fp+rise+float2(5.2, 1.3)+1.1*q));
	c += mix(A.rgb, B.rgb, 0.4) * haze * (0.05 + 0.11*glow) * (0.9 + 0.2*Bass);
	for (int i = 0; i < 28; i++) {
		float n = float(i);
		// What makes each light its own, worked out on the CPU
		// (bokehLights): the hash, of a sine, comes out otherwise on
		// another GPU or in software, and a frame drawn there put every
		// light elsewhere for a moment (#470).
		float4 l = Lights[i];
		float h1 = l.x; float h2 = l.y; float h3 = l.z; float h4 = l.w;
		// Three close to the lens, fifteen far, ten between.
		float huge = 1.0 - step(2.5, n);
		float near = step(17.5, n);
		float rad = mix(0.016+0.036*h3, 0.05+0.11*h3*h3, near);
		rad = mix(rad, 0.26+0.14*h3, huge);
		float soft = mix(mix(0.62, 0.16, near), 0.5, huge);
		float speed = mix(0.4, 1.0, near) * (0.5 + 0.5*h4);
		// Spread evenly across, each then swaying about its place. Each
		// rises through a span that takes it, sway and all, wholly out of
		// sight at both ends, at the same pace on screen whatever the
		// span: the three close to the lens, a third of the height
		// across, wrapped round with their soft rims still in sight in a
		// span of 1.5, if too faint to see.
		float span = max(1.5, 1.0+2.0*(rad+0.03));
		float climb = fract(n*0.754878+0.2*h2-t*0.012*speed/span)*span - (span-1.0)/2.0;
		float2 at = float2(fract(n*0.618034+0.13*h1)*(aspect+0.4)-0.2, climb);
		at += float2(0.04*sin(t*(0.1+0.12*h4)+h2*6.28), 0.025*sin(t*(0.15+0.1*h1)+h4*6.28));
		float2 rel = (p - at) / rad;
		float d = length(rel);
		if (d < 1.0) {
			float disc = 1.0 - smoothstep(1.0-soft, 1.0, d);
			float rim = smoothstep(1.0-soft*2.4, 1.0-soft*0.7, d) * disc * near;
			// Brighter on the lamp's side, as a lens shades its discs.
			float shade = 0.86 - 0.14*rel.y - 0.1*rel.x;
			float3 col = mix(A.rgb, B.rgb, smoothstep(0.25, 0.75, h4));
			col = mix(col, C.rgb, smoothstep(0.7, 0.95, h1)*0.7);
			float breath = 0.72 + 0.28*sin(t*(0.25+0.4*h2)+h3*30.0);
			float lit = 0.55 + 1.1*exp(-dot(at-lamp, at-lamp)*1.2);
			float amt = mix(0.06+0.06*h3, 0.1+0.1*h3, near);
			amt = mix(amt, 0.035, huge) * breath * lit * (0.9 + 0.2*Bass);
			float3 light = col*(disc*shade*amt) + mix(col, float3(1), 0.45)*(rim*amt*0.85);
			c = screen(c, light);
		}
	}
	// Darker away from the lamp, and under the controls.
	float g = length((uv - float2(0.42, 0.36)) * float2(1.0, 1.2));
	c *= 1.06 - 0.5*smoothstep(0.2, 0.95, g);
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val AURORA = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}

const float horizon = 0.8;

// curtain is the light of a curtain at (x, y), y down from the top of
// the sky: the one near us for n of 0, the far one for 1.
float3 curtain(float x, float y, float t, float n) {
	float xs = x*(1.0+0.6*n) + n*3.7;
	// The folds it hangs in: where it turns toward us there is more of
	// it to look through.
	float w1 = xs*1.7 + t*0.15 + n*2.1;
	float w2 = xs*3.9 - t*0.23 + n*4.7;
	float u = xs + 0.2*sin(w1) + 0.08*sin(w2);
	float press = 1.0 / (0.35 + abs(1.0+0.34*cos(w1)+0.312*cos(w2)));
	float hem = 0.52 - 0.25*n + 0.085*sin(xs*0.8+t*0.1+n) + 0.05*sin(u*2.3-t*0.18);
	float d = hem - y;
	if (d < -0.08) {
		return float3(0);
	}
	float fine = 0.6*noise(float2(u*13.0, t*0.3+n*7.0)) + 0.4*noise(float2(u*31.0+4.0, t*0.45));
	float broad = noise(float2(u*4.0+n*11.0, t*0.16));
	// Light surges along it, and with the bass; stretches of it fade
	// away and come back.
	float surge = smoothstep(0.3, 0.8, noise(float2(u*0.8-t*0.3, t*0.06+n*3.0)));
	float beat = smoothstep(0.35, 0.75, noise(float2(u*1.6-t*1.1, n*5.0)));
	float life = 0.3 + 0.7*smoothstep(0.28, 0.62, noise(float2(xs*0.45+3.0+n*9.0, t*0.045)));
	float power = life * (0.55 + 0.7*surge + 0.7*Bass*beat);
	// Some rays reach far higher than others.
	float reach = (0.3 + 1.3*broad*broad) * (0.7 + 0.5*surge + 0.4*Bass);
	float up = max(d, 0.0);
	float body = exp(-up * (2.7 + 2.6*n) / reach);
	float hot = exp(-up * 30.0);
	float ray = 0.3 + 0.7*smoothstep(0.25, 0.75, 0.5*broad+0.5*fine);
	float v = smoothstep(-0.08, 0.012, d) * (body*ray + 0.3*hot*(0.55+0.45*fine)) * press * power * (0.66 - 0.28*n);
	float3 col = mix(A.rgb, B.rgb, smoothstep(0.02*reach, 0.5*reach, up));
	col = mix(col, C.rgb, 0.35*hot);
	return col * v;
}

// hill is how high the hills stand at x, as a height of the picture.
float hill(float x) {
	return horizon - 0.003 - 0.02*noise(float2(x*1.4+3.0, 1.0)) - 0.007*noise(float2(x*5.0, 7.0));
}

// sky is the sky at (x, y), with its hills.
float3 sky(float x, float y, float t) {
	// The night, lighter toward the horizon, where the aurora lights it.
	float3 c = Deep.rgb * (0.6 + 0.75*y*y);
	c += A.rgb * 0.07 * smoothstep(0.4, horizon, y) * (0.7 + 0.6*Bass);
	c = screen(c, curtain(x, y, t, 1.0));
	c = screen(c, curtain(x, y, t, 0.0));
	return mix(c, Deep.rgb*0.4, smoothstep(0.0, 0.005, y-hill(x)));
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float x = uv.x * size.x / size.y;
	float t = Time;
	float3 c = float3(0);
	if (uv.y < horizon) {
		c = sky(x, uv.y, t);
	} else {
		// The lake: the sky upside down, drawn out toward us, broken by
		// its ripples, more the nearer they are.
		float depth = (uv.y - horizon) / (1.0 - horizon);
		float wob = noise(float2(x*16.0, uv.y*90.0-t*0.5)) - 0.5;
		c = sky(x+0.01*wob*depth, horizon-(uv.y-horizon)*2.3-0.035*wob*(0.3+depth), t);
		c = c*(0.85-0.35*depth) + Deep.rgb*0.06;
		// Light caught on the ripples.
		c += A.rgb * 0.05 * smoothstep(0.7, 0.9, noise(float2(x*9.0, uv.y*160.0+t*0.4))) * (1.0 - depth);
	}
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val STARS = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float2 p = pos / size.y * 2.0;
	float t = Time;
	float2 rise = float2(t*0.018, -t*0.012);
	float2 q = float2(fbm(p+rise+float2(0, t*0.01)), fbm(p+rise+float2(5.2, 1.3)-float2(t*0.012, 0)));
	float f = fbm(p + rise + 0.9*q);
	// Broad banks of it, most of it in a band across the sky.
	float bank = fbm(p*0.45 + rise*0.6 + float2(3.7, 0));
	float across = (uv.y - 0.46 + (uv.x-0.5)*0.36) * 2.0;
	float m = 0.3 + 0.7*exp(-across*across);
	float cloud = smoothstep(0.34-0.05*Bass, 0.86, f) * (0.3 + 0.8*smoothstep(0.3, 0.65, bank)) * m;
	float3 c = Deep.rgb * (0.8 + 0.45*uv.y);
	c = mix(c, A.rgb, min(cloud*(0.5+0.3*Bass), 1.0));
	c += B.rgb * cloud * cloud * 0.12;
	// Darker at the corners.
	float g = length((uv - float2(0.5, 0.45)) * float2(1.0, 1.2));
	c *= 1.06 - 0.4*smoothstep(0.25, 0.95, g);
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val DEEP = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}

// snow is the light at pos of what drifts in a grid of cell, a share
// dense of the cells holding a speck rad across, each wandering about
// its place.
float snow(float2 pos, float cell, float seed, float dense, float rad, float t) {
	float2 sp = pos / cell;
	float2 id = floor(sp) + float2(seed, seed*1.7);
	float h = hash(id);
	if (h > dense) {
		return 0.0;
	}
	float2 at = float2(hash(id+float2(1.3, 2.9)), hash(id+float2(8.1, 4.3)))*0.6 + 0.2;
	at += 0.1 * float2(sin(t*(0.3+h)+h*40.0), cos(t*(0.25+0.5*h)+h*17.0));
	float d = length((fract(sp)-at)*cell) / max(rad, 0.7);
	return exp(-d*d) * (0.4 + 0.6*hash(id+float2(5.7, 0.9)));
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float aspect = size.x / size.y;
	float t = Time;
	// The swell.
	float2 q = uv + float2(0.012*sin(t*0.21+uv.y*3.0), 0.008*sin(t*0.17+uv.x*2.6));
	float2 p = float2(q.x*aspect, q.y);
	// The water: the cover's color under the surface, black far down.
	float3 c = mix(A.rgb*0.4, Deep.rgb*0.7, smoothstep(0.0, 0.6, q.y));
	c = mix(c, Deep.rgb*0.2, smoothstep(0.45, 1.05, q.y));
	// The shafts come from where the light comes in, far above the
	// picture, so nearly side by side: uneven across, in broad ones and fine, and thinning along
	// their length.
	float2 rel = p - float2(0.3*aspect, -1.2);
	float dist = length(rel);
	float ang = rel.x / rel.y;
	float n1 = noise(float2(ang*13.0+t*0.05, t*0.07));
	float n2 = noise(float2(ang*34.0-t*0.08, t*0.11+4.0));
	float n3 = noise(float2(ang*5.5+9.0, t*0.04));
	float shaft = smoothstep(0.42-0.08*Bass, 0.85, 0.5*n1+0.25*n2+0.35*n3);
	float reach = exp(-q.y * (2.1 - 0.5*Bass));
	float wisp = 0.65 + 0.35*fbm(float2(ang*10.0, dist*2.0-t*0.05));
	float light = shaft * reach * wisp;
	c += mix(B.rgb, C.rgb, 0.35) * light * (0.3 + 0.3*Bass);
	c += A.rgb * 0.16 * exp(-q.y*3.2) * (0.8 + 0.4*Bass);
	// The shimmer just under the surface.
	float ca = noise(p*float2(9.0, 5.0)+float2(t*0.3, t*0.12)) * noise(p*float2(7.0, 6.0)-float2(t*0.22, -t*0.1));
	c += C.rgb * smoothstep(0.3, 0.6, ca) * 0.1 * (1.0 - smoothstep(0.0, 0.35, q.y));
	// What drifts in the water, sinking: the far, the nearer, and a few
	// close to the eye, large and faint; brightest in a shaft.
	float drift = size.y * 0.02 * sin(t*0.13);
	float2 at = q * size;
	float s1 = snow(at+float2(drift, -t*size.y*0.006), size.y/34, 3.0, 0.5, size.y*0.0016, t);
	float s2 = snow(at+float2(drift*1.6, -t*size.y*0.011), size.y/20, 7.0, 0.4, size.y*0.0028, t);
	float s3 = snow(at+float2(drift*2.4, -t*size.y*0.018), size.y/9, 11.0, 0.35, size.y*0.009, t);
	float lit = 0.25 + 1.3*light + 0.5*reach;
	c += C.rgb * (s1*0.22 + s2*0.36 + s3*0.1) * lit;
	// Darker at the corners, and under the controls.
	float g = length((uv - float2(0.45, 0.3)) * float2(1.0, 1.1));
	c *= 1.05 - 0.4*smoothstep(0.3, 1.0, g);
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val MOON = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}

uniform float4 Drops[8];

const float horizon = 0.32;
const float life = 4.5;

// Where the moon is: across, as a share of the width, how far above the
// water, as a share of the height, and how large.
const float moonAt = 0.6;
const float moonUp = 0.105;
const float moonR = 0.028;

// plane is where on the water the point of the picture at height y (a
// share of it) and x across from its middle (in heights) lies: across,
// and away.
float2 plane(float x, float y) {
	float z = 1.0 / (y - horizon + 0.2);
	return float2(x*z*0.45, z);
}

// peak is a row of peaks along x, from 0 in their saddles to 1.
float peak(float x) {
	return 1.0 - abs(sin(x));
}

// sky is the sky at x across (in heights) and up above the water (a
// share of the height), with its hills: the moon at mx, its face as it
// is in the sky, or, with soft of 1, as the water holds it, all light
// and no edge.
float3 sky(float x, float up, float mx, float t, float soft) {
	// The night, lighter toward the water.
	float3 c = Deep.rgb * (0.42 + 1.0*exp(-max(up, 0.0)*3.4));
	float2 rel = float2(x-mx, up-moonUp);
	float d = length(rel);
	// Thin cloud, lying in streaks, drifting.
	float veil = smoothstep(0.4, 0.82, fbm(float2(x*1.9+t*0.012, up*9.0)+float2(3.1, 0.7)));
	// The moon's light in the air: far out, nearer, about its face, and
	// in the cloud.
	float wide = 1.0 / (1.0 + d*d*10.0);
	float near = exp(-d * 7.5);
	c += A.rgb * wide * (0.24 + 0.1*Bass);
	c += mix(A.rgb, B.rgb, 0.6) * near * (0.26 + 0.12*Bass);
	c += mix(B.rgb, C.rgb, 0.5) * 0.2 * exp(-d*24.0);
	c += mix(A.rgb, B.rgb, 0.5) * veil * (0.025 + 0.2*near + 0.09*wide);
	// The moon itself: soft at its edge, dimmer toward it, behind the
	// cloud.
	float3 face = mix(B.rgb, C.rgb, 0.75);
	float disc = (1.0 - smoothstep(moonR-0.008, moonR+0.005, d)) * (1.0 - soft);
	if (disc > 0.0) {
		// Its seas, faintly.
		float seas = noise(rel*42.0+float2(4.3, 1.9)) + 0.5*noise(rel*95.0+float2(1.1, 7.7)) - 0.75;
		// Never darker than the light about it, whatever the cover.
		c = mix(c, max(face*(0.93-0.16*d*d/(moonR*moonR)+0.13*seas), c*(1.12+0.13*seas)), disc*(0.97-0.3*veil));
	}
	c += face * 0.8 * exp(-d*d*330.0) * soft;
	// The hills: the far range half lost in the air, lighter under the
	// moon, where they part; the near one dark.
	float under = 1.0 / (1.0 + (x-mx)*(x-mx)*5.0);
	// Their outlines are drawn, not found in the noise, which differs
	// from one machine to the next.
	float far = (0.02 + 0.1*(0.5*peak(x*1.3+0.4)+0.32*peak(x*2.9+2.0)+0.18*(0.5+0.5*sin(x*7.1+1.0)))) * (1.0 - 0.5*exp(-(x-mx)*(x-mx)*7.0));
	c = mix(c, Deep.rgb*0.52+A.rgb*(0.02+0.07*under), 0.85*smoothstep(0.0, 0.009, far-up));
	float nigh = 0.006 + 0.055*(0.6*peak(x*2.3+5.0)+0.4*(0.5+0.5*sin(x*5.9+1.3)))*(0.3+0.7*(0.5+0.5*sin(x*1.1+3.6)));
	c = mix(c, Deep.rgb*0.3+A.rgb*0.02*under, 0.94*smoothstep(0.0, 0.007, nigh-up));
	// The mist on the water, which hides their feet.
	float mist = exp(-abs(up)*27.0) * (0.55 + 0.45*noise(float2(x*2.2+t*0.02, 1.7)));
	c = mix(c, Deep.rgb*0.75+A.rgb*0.05+B.rgb*(0.13+0.27*under), 0.78*mist);
	return c;
}

// turn is which way the water slopes at a corner of the noise.
float2 turn(float2 p) {
	float a = hash(p) * 6.2831853;
	return float2(cos(a), sin(a));
}

// wave is a noise of slopes, about nothing, without the squares of the
// other: the water's.
float wave(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * f * (f*(f*6.0-15.0) + 10.0);
	float a = dot(turn(i), f);
	float b = dot(turn(i+float2(1, 0)), f-float2(1, 0));
	float c = dot(turn(i+float2(0, 1)), f-float2(0, 1));
	float d = dot(turn(i+float2(1, 1)), f-float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// swell is the slope of the small waves at pl on the water, across and
// away, the picture px pixels high: long low crests of three sizes, in
// two trains that cross one another and go opposite ways, so that the
// water glitters rather than slides; in gusts; each size gone where it
// is too fine to paint.
float2 swell(float2 pl, float t, float px) {
	float z2 = pl.y * pl.y;
	float f1 = smoothstep(1.5, 4.5, 0.085*px/z2);
	float f2 = smoothstep(1.5, 4.5, 0.039*px/z2);
	float f3 = smoothstep(1.5, 4.5, 0.019*px/z2);
	float2 pa = float2(0.906*pl.x+0.423*pl.y, -0.423*pl.x+0.906*pl.y);
	float2 pb = float2(0.94*pl.x-0.342*pl.y, 0.342*pl.x+0.94*pl.y);
	float away = 1.3 * f1 * (wave(pa*float2(6.2, 20.0)+float2(t*0.1, t*0.3)) + wave(pb*float2(5.4, 23.0)+float2(40.0-t*0.08, -t*0.26)));
	away += 0.8 * f2 * (wave(pb*float2(14.0, 44.0)+float2(t*0.16, t*0.5)) + wave(pa*float2(12.0, 51.0)+float2(17.0-t*0.13, -t*0.44)));
	away += 0.5 * f3 * (wave(pa*float2(30.0, 90.0)+float2(t*0.2, t*0.8)) + wave(pb*float2(27.0, 101.0)+float2(9.0-t*0.2, -t*0.7)));
	float across = 1.5*f1*wave(pb*float2(7.0, 17.0)+float2(71.0+t*0.09, t*0.2)) + 1.0*f2*wave(pa*float2(15.0, 40.0)+float2(53.0-t*0.12, -t*0.4)) + 0.6*f3*wave(pb*float2(31.0, 83.0)+float2(23.0+t*0.2, t*0.6));
	float gust = 0.55 + 0.9*noise(pl*float2(2.6, 1.1)+float2(t*0.05, 3.0));
	return float2(across, away) * gust;
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float aspect = size.x / size.y;
	float x = uv.x * aspect;
	float mx = moonAt * aspect;
	float t = Time;
	float3 c = float3(0);
	if (uv.y < horizon) {
		c = sky(x, horizon-uv.y, mx, t, 0.0);
	} else {
		float below = uv.y - horizon;
		float depth = below / (1.0 - horizon);
		float2 pl = plane(x-0.5*aspect, uv.y);
		// The rings of the drops: a few crests behind a front that
		// widens, lower as they spread, gone where too fine to paint.
		float2 ring = float2(0);
		float splash = 0.0;
		for (int i = 0; i < 8; i++) {
			float4 dr = Drops[i];
			float age = t - dr.z;
			if (dr.w > 0.0 && age > 0.0 && age < life) {
				float2 off = pl - plane((dr.x-0.5)*aspect, 0.5+0.46*dr.y);
				float d = length(off);
				float r = 0.012 + 0.058*age;
				float u = d - r;
				float k = (u + 0.036) / 0.052;
				float left = 1.0 - age/life;
				float amp = dr.w * smoothstep(0.0, 0.15, age) * pow(left, 1.3) / (1.0 + 3.0*r);
				ring += off / max(d, 0.0001) * (cos(u*150.0) * exp(-k*k) * amp);
				splash += exp(-d*d*7000.0) * dr.w * (1.0 - smoothstep(0.0, 0.32, age));
			}
		}
		ring *= smoothstep(1.5, 4.0, 0.042*size.y/(pl.y*pl.y));
		float2 tilt = swell(pl, t, size.y)*(0.78+0.34*Bass) + ring*2.0;
		// The water holds the sky upside down, each wave turning it a
		// little: more the nearer, so that the moon's image comes apart
		// into glints toward us.
		float up = max(below*(1.0+tilt.y), 0.002);
		c = sky(x+tilt.x*(0.012+0.24*below), up, mx, t, 1.0);
		// Darker the more steeply we look into it; its glints as bright.
		float hot = smoothstep(0.38, 0.72, max(c.r, max(c.g, c.b)));
		c *= mix(0.88-0.46*depth, 0.96, hot);
		c += Deep.rgb * 0.04;
		// The mist lies out over the far water, drifting.
		c += mix(A.rgb, B.rgb, 0.6) * 0.07 * exp(-below*9.0) * (0.4 + 0.9*fbm(float2(x*1.6+t*0.016, below*14.0)+float2(1.3, 6.1)));
		// The rings catch the moon on the side that faces it.
		float lit = dot(ring, normalize(float2((mx-x)*0.7, 1.0)));
		float path = 1.0 / (1.0 + (x-mx)*(x-mx)*7.0);
		c += mix(A.rgb, C.rgb, 0.55) * max(lit, 0.0) * (0.5 + 0.9*path);
		c *= 1.0 - 0.45*clamp(-lit, 0.0, 1.0);
		c += C.rgb * 0.45 * min(splash, 1.0);
	}
	// Darker at the corners.
	float g = length((uv - float2(0.56, 0.36)) * float2(1.0, 1.15));
	c *= 1.05 - 0.4*smoothstep(0.3, 1.0, g);
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val POOL = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 Deep;
uniform float4 A;
uniform float4 B;
uniform float4 C;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}
float noise(float2 p) {
	float2 i = floor(p);
	float2 f = fract(p);
	float2 u = f * f * (3.0 - 2.0*f);
	float a = hash(i);
	float b = hash(i + float2(1, 0));
	float c = hash(i + float2(0, 1));
	float d = hash(i + float2(1, 1));
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// fbm is the fog's noise, of five octaves.
float fbm(float2 p) {
	float v = 0.0;
	float amp = 0.5;
	for (int i = 0; i < 5; i++) {
		v += amp * noise(p);
		p = p*2.03 + float2(1.7, 9.2);
		amp *= 0.5;
	}
	return v;
}

// screen adds light to c as light adds on film: never past white, and
// gently where it is already bright.
float3 screen(float3 c, float3 light) {
	return 1.0 - (1.0-c)*(1.0-min(light, float3(1)));
}

// grain is a grain too fine to see, which keeps the dark gradients from
// showing in bands.
float grain(float2 pos) {
	return (hash(pos*1.31+float2(0.7, 3.3)) - 0.5) * 0.008;
}

uniform float4 Drops[8];
uniform float4 Leaves[6];

const float life = 3.4;

// reach is how far the ring of a drop has gone, age seconds after it
// fell, in heights of the picture: fast at first, then slowing.
float reach(float age) {
	return 0.34 * (1.0 - exp(-0.7*age));
}

// dropAt is where a drop fell, across and down, in heights.
float2 dropAt(float4 dr, float aspect) {
	return float2(dr.x*aspect, 0.08+0.84*dr.y);
}

// leaf is the leaf lf at p: how much of it covers p, soft over soft
// heights at its edge, and where across it p is, from one edge at -1 to
// the other at 1.
float2 leaf(float2 p, float4 lf, float aspect, float soft) {
	if (lf.w <= 0.0) {
		return float2(0);
	}
	float2 rel = p - float2(lf.x*aspect, lf.y);
	float2 l = float2(rel.x*cos(lf.z)+rel.y*sin(lf.z), rel.y*cos(lf.z)-rel.x*sin(lf.z)) / lf.w;
	float wide = 0.34 * (1.0 - l.x*l.x);
	return float2(smoothstep(0.0, soft/lf.w, wide-abs(l.y)), l.y/0.34);
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float aspect = size.x / size.y;
	float2 p = float2(uv.x*aspect, uv.y);
	float t = Time;
	// The rings bend what lies under them, and lighten the water they
	// have just crossed.
	float2 bend = float2(0);
	float wash = 0.0;
	for (int i = 0; i < 8; i++) {
		float4 dr = Drops[i];
		float age = t - dr.z;
		if (dr.w > 0.0 && age > 0.0 && age < life) {
			float2 off = p - dropAt(dr, aspect);
			float d = length(off);
			float u = d - reach(age);
			float env = exp(-u*u/0.0012) * dr.w * (1.0 - age/life);
			bend += off / max(d, 0.0001) * (sin(u*110.0) * env * 0.012);
			wash += env * smoothstep(0.0, 0.3, age);
		}
	}
	// Where the sun lies on the water: more of it toward the corner it
	// shines from, in two steps, each with an edge; a little more of it
	// with the bass.
	float v = 0.5 + 0.25*sin(p.x*3.1+t*0.07+1.3*sin(p.y*2.3-t*0.05)) + 0.25*sin(p.y*3.7-t*0.06+1.1*sin(p.x*2.9+t*0.04));
	v += 0.3*(0.5-0.5*(uv.x+uv.y)) + 0.05*Bass;
	float e = 2.2 / size.y;
	float3 c = Deep.rgb;
	c = mix(c, A.rgb, smoothstep(-e, e, v-0.56));
	c = mix(c, B.rgb, smoothstep(-e, e, v-0.8));
	c = mix(c, B.rgb, min(0.3*wash, 0.4));
	// The shadows of the leaves, on the floor.
	for (int n = 0; n < 6; n++) {
		float2 lf = leaf(p+bend-float2(0.012, 0.018), Leaves[n], aspect, 5.0/size.y);
		c = mix(c, Deep.rgb*0.76, 0.5*lf.x);
	}
	c += grain(pos);
	return float4(clamp(c, 0.0, 1.0), 1);
}
"""

    const val POOLOVER = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 C;
uniform float Opacity;

uniform float4 Drops[8];
uniform float4 Leaves[6];

const float life = 3.4;

// reach is how far the ring of a drop has gone, age seconds after it
// fell, in heights of the picture: fast at first, then slowing.
float reach(float age) {
	return 0.34 * (1.0 - exp(-0.7*age));
}

// dropAt is where a drop fell, across and down, in heights.
float2 dropAt(float4 dr, float aspect) {
	return float2(dr.x*aspect, 0.08+0.84*dr.y);
}

// leaf is the leaf lf at p: how much of it covers p, soft over soft
// heights at its edge, and where across it p is, from one edge at -1 to
// the other at 1.
float2 leaf(float2 p, float4 lf, float aspect, float soft) {
	if (lf.w <= 0.0) {
		return float2(0);
	}
	float2 rel = p - float2(lf.x*aspect, lf.y);
	float2 l = float2(rel.x*cos(lf.z)+rel.y*sin(lf.z), rel.y*cos(lf.z)-rel.x*sin(lf.z)) / lf.w;
	float wide = 0.34 * (1.0 - l.x*l.x);
	return float2(smoothstep(0.0, soft/lf.w, wide-abs(l.y)), l.y/0.34);
}
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}

// spot is where in its cell the corner of the net of cell g is, moving.
float2 spot(float2 g, float t) {
	float2 h = float2(hash(g), hash(g+float2(17.3, 5.1)));
	return 0.5 + 0.36*sin(t*0.45+6.2831853*h);
}

// net is how far x is from the nearest line of the net, in cells: the
// lines run midway between the spots of neighboring cells.
float net(float2 x, float t) {
	float2 n = floor(x);
	float2 f = fract(x);
	float2 mg = float2(0);
	float2 mr = float2(0);
	float md = 8.0;
	for (int j = 0; j < 3; j++) {
		for (int i = 0; i < 3; i++) {
			float2 g = float2(float(i)-1.0, float(j)-1.0);
			float2 r = g + spot(n+g, t) - f;
			float d = dot(r, r);
			if (d < md) {
				md = d;
				mr = r;
				mg = g;
			}
		}
	}
	// The cells about the nearest spot's: its neighbors are among them,
	// the spots keeping well inside their cells.
	md = 8.0;
	for (int j = 0; j < 3; j++) {
		for (int i = 0; i < 3; i++) {
			float2 g = mg + float2(float(i)-1.0, float(j)-1.0);
			float2 r = g + spot(n+g, t) - f;
			if (dot(mr-r, mr-r) > 0.00001) {
				md = min(md, dot(0.5*(mr+r), normalize(r-mr)));
			}
		}
	}
	return md;
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float aspect = size.x / size.y;
	float2 p = float2(uv.x*aspect, uv.y);
	float t = Time;
	// A line is as thick on a large window as on a small one looks.
	float thick = max(1.0, size.y/820.0);
	float3 col = float3(0);
	float al = 0.0;
	// The rings, which bend the net under them.
	float ring = 0.0;
	float2 bend = float2(0);
	for (int i = 0; i < 8; i++) {
		float4 dr = Drops[i];
		float age = t - dr.z;
		if (dr.w > 0.0 && age > 0.0 && age < life) {
			float2 off = p - dropAt(dr, aspect);
			float d = length(off);
			float r = reach(age);
			float u = d - r;
			bend += off / max(d, 0.0001) * (sin(u*110.0) * exp(-u*u/0.0012) * dr.w * (1.0 - age/life) * 0.012);
			float left = 1.0 - age/life;
			float fade = min(dr.w*1.2, 1.0) * pow(left, 1.5);
			float w = thick * (1.9 - 1.1*age/life);
			for (int k = 0; k < 3; k++) {
				float n = float(k);
				// The inner ones follow the first, fainter and finer.
				float rr = r * (1.0 - 0.28*n);
				float far = abs(d-rr) * size.y;
				float wk = w * (1.0 - 0.22*n);
				float show = smoothstep(0.012, 0.03, rr) * (1.0 - 0.33*n);
				ring = max(ring, (1.0-smoothstep(wk-0.7, wk+0.7, far))*fade*show);
			}
		}
	}
	// The net of light, swaying: its lines waver, as water draws them,
	// and are thicker in places.
	float2 sway = float2(sin(p.y*6.3+t*0.31)+0.45*sin(p.y*15.0+p.x*4.0-t*0.42), cos(p.x*5.7-t*0.27)+0.45*cos(p.x*14.0+p.y*5.0+t*0.37));
	float2 q = (p + bend + 0.04*sway) * 3.6;
	float far = net(q, t) / 3.6 * size.y;
	float w = 0.0022 * size.y * (0.75 + 0.6*smoothstep(-0.6, 0.8, sin(q.x*1.3+q.y*0.9+t*0.2)));
	float web = (1.0 - smoothstep(w-0.7, w+0.7, far)) * (0.36 + 0.3*Bass);
	col = C.rgb * web;
	al = web;
	col = col*(1.0-ring) + C.rgb*ring;
	al = al*(1.0-ring) + ring;
	// The glints, in a grid, one in some of its cells, each in its own
	// time.
	float cell = size.y / 3.3;
	float2 sp = pos / cell;
	float2 id = floor(sp);
	float h = hash(id + float2(3.7, 9.1));
	if (h < 0.62) {
		float h2 = hash(id + float2(8.3, 1.9));
		float2 at = float2(hash(id+float2(1.3, 2.9)), hash(id+float2(6.1, 4.3)))*0.6 + 0.2;
		float tw = pow(max(sin(t*(0.5+0.7*h2)+h*60.0), 0.0), 5.0);
		float rad = (0.015 + 0.016*h2) * size.y * (0.4 + 0.6*tw) * (0.9 + 0.3*Bass);
		float2 rel = abs((fract(sp)-at)*cell) / rad;
		float star = pow(rel.x, 0.55) + pow(rel.y, 0.55);
		float m = (1.0 - smoothstep(0.9, 1.0, star)) * smoothstep(0.0, 0.25, tw);
		col = col*(1.0-m) + float3(1)*m;
		al = al*(1.0-m) + m;
	}
	// The leaves: two greens either side of the rib.
	for (int k = 0; k < 6; k++) {
		float2 lf = leaf(p, Leaves[k], aspect, 1.4/size.y);
		if (lf.x > 0.0) {
			float3 green = mix(float3(0.62, 0.82, 0.36), float3(0.8, 0.92, 0.46), step(0.0, lf.y));
			green = mix(float3(0.5, 0.72, 0.3), green, smoothstep(0.03, 0.09, abs(lf.y)));
			col = col*(1.0-lf.x) + green*lf.x;
			al = al*(1.0-lf.x) + lf.x;
		}
	}
	return float4(col, al) * Opacity;
}
"""

    const val STARSOVER = """uniform float2 Size;
uniform float Time;
uniform float Bass;
uniform float4 C;
uniform float Opacity;
uniform float Dense;
uniform float Horizon;
uniform float Shoot;
uniform float4 Moon;
float hash(float2 p) {
	return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float hash1(float n) {
	return hash(float2(n*1.37, 17.0-n*0.61));
}

// starColor is the color of a star as warm as warm: blue-white to amber.
float3 starColor(float warm) {
	return mix(float3(0.76, 0.85, 1.0), float3(1.0, 0.9, 0.76), smoothstep(0.35, 0.95, warm));
}

// layer is the light at pos of the stars of a grid of cell DIPs, one in
// a cell at most, a share dense of the cells, rad DIPs across; and how
// warm the star is.
float2 layer(float2 pos, float cell, float seed, float dense, float rad, float t) {
	float2 sp = pos / cell;
	float2 id = floor(sp) + float2(seed, seed*1.7);
	float h = hash(id);
	if (h > dense) {
		return float2(0);
	}
	float2 at = float2(hash(id+float2(1.3, 2.9)), hash(id+float2(8.1, 4.3)))*0.7 + 0.15;
	float bright = hash(id + float2(5.7, 0.9));
	float d = length((fract(sp)-at)*cell) / (rad * (0.75 + 0.5*bright));
	float glint = 0.72 + 0.28*sin(t*(0.5+1.6*bright)+h*90.0);
	return float2(exp(-d*d*1.4)*(0.25+0.75*bright*bright)*glint, hash(id+float2(2.2, 6.1)));
}

// flare is a bright star: its core, its halo, and for the brightest
// their spikes.
float2 flare(float2 pos, float cell, float seed, float dense, float t) {
	float2 sp = pos / cell;
	float2 id = floor(sp) + float2(seed, seed*1.7);
	float h = hash(id);
	if (h > dense) {
		return float2(0);
	}
	float2 at = float2(hash(id+float2(1.3, 2.9)), hash(id+float2(8.1, 4.3)))*0.6 + 0.2;
	float bright = hash(id + float2(5.7, 0.9));
	float2 rel = (fract(sp) - at) * cell;
	float d = length(rel);
	float glint = 0.8 + 0.2*sin(t*(0.4+1.1*bright)+h*90.0);
	float v = exp(-d*d*0.55) + (0.1+0.08*Bass)*exp(-d*0.22);
	float spike = exp(-abs(rel.x)*0.16)*exp(-rel.y*rel.y*1.1) + exp(-abs(rel.y)*0.16)*exp(-rel.x*rel.x*1.1);
	v += 0.28 * spike * smoothstep(0.45, 0.9, bright) * glint;
	return float2(v*(0.6+0.4*bright)*glint, hash(id+float2(2.2, 6.1)));
}
float4 main(float2 pos) {
	float2 size = Size;
	float2 uv = pos / size;
	float t = Time;
	// The sky turns, a little; the near stars faster.
	float2 turn = float2(t*0.35, t*0.09);
	float2 a = layer(pos+turn, 44.0, 1.0, 0.3*Dense, 0.8, t);
	float2 b = layer(pos+turn*1.3, 96.0, 5.0, 0.3*Dense, 1.1, t);
	float2 f = flare(pos+turn*1.6, 230.0, 9.0, 0.42*Dense, t);
	float3 light = starColor(a.y)*a.x*0.75 + starColor(b.y)*b.x + mix(starColor(f.y), C.rgb, 0.15)*f.x;
	// Fewer low in the sky, and none below the horizon.
	light *= (1.0 - smoothstep(Horizon-min(0.25, Horizon*0.4), Horizon-0.02, uv.y)) * (1.0 - 0.3*uv.y);
	if (Moon.z > 0.0) {
		// None over the moon, and few in its light.
		light *= smoothstep(Moon.z, Moon.z*5.0, length((uv-Moon.xy)*float2(size.x/size.y, 1)));
	}
	if (Shoot > 0.5) {
		// A shooting star, every so often.
		float every = floor(t / 19.0);
		float ph = t - every*19.0;
		if (ph < 1.0) {
			float side = 1.0;
			if (hash1(every+11.0) > 0.5) {
				side = -1.0;
			}
			float2 dir = normalize(float2(side*(0.8+0.4*hash1(every+7.0)), 0.3+0.3*hash1(every+9.0)));
			float2 from = float2((0.5-side*(0.1+0.25*hash1(every+0.5)))*size.x, (0.06+0.3*hash1(every+3.5))*size.y);
			float2 rel = pos - (from + dir*ph*0.5*size.y);
			float behind = -dot(rel, dir);
			float off = rel.x*dir.y - rel.y*dir.x;
			float trail = 0.0;
			if (behind > 0.0) {
				trail = exp(-behind/(0.09*size.y)) * exp(-off*off*0.9/(1.0+behind*0.03));
			}
			float show = smoothstep(0.0, 0.12, ph) * (1.0 - smoothstep(0.55, 1.0, ph));
			light += float3(0.88, 0.94, 1.0) * (0.6*trail + exp(-dot(rel, rel)*0.35)) * show;
		}
	}
	light = min(light, float3(1));
	return float4(light, max(light.r, max(light.g, light.b))) * Opacity;
}
"""


    /** 该背景风格要用的着色器（STATIC 没有）；来源 BackdropStyle 枚举。 */
    fun source(style: BackdropStyle): String? = when (style) {
        BackdropStyle.FOG -> FOG
        BackdropStyle.SILK -> SILK
        BackdropStyle.BOKEH -> BOKEH
        BackdropStyle.AURORA -> AURORA
        BackdropStyle.STARS -> STARS
        BackdropStyle.DEEP -> DEEP
        BackdropStyle.MOON -> MOON
        BackdropStyle.RIPPLE -> POOL
        BackdropStyle.STATIC -> null
    }

    /** 叠在场景上的第二层（星星 / 水网）：只有星空、极光、月夜、波纹有。 */
    fun overSource(style: BackdropStyle): String? = when (style) {
        BackdropStyle.STARS, BackdropStyle.AURORA, BackdropStyle.MOON -> STARSOVER
        BackdropStyle.RIPPLE -> POOLOVER
        else -> null
    }
}
