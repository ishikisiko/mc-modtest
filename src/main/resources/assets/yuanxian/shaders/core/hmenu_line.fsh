#version 150

uniform sampler2D Sampler0;
uniform vec4 Colour, Clip, Dash;
uniform vec2 Light;
uniform float Width, Fade, Reach;
in vec2 design, world;
in float along, side;
out vec4 fragColor;

void main() {
    if (length(world) > Reach || design.y < Clip.y || design.y > Clip.w || design.x < Clip.x || design.x > Clip.z) discard;
    if (Dash.x > 0.) {
        float q = mod(along, Dash.x + Dash.y + Dash.z + Dash.w);
        if (q > Dash.x && q < Dash.x + Dash.y || q > Dash.x + Dash.y + Dash.z) discard;
    }
    float a = clamp(Width * .5 + .5 - abs(side), 0., 1.) * Colour.a;
    a *= smoothstep(Clip.x, Clip.x + Fade, design.x) * smoothstep(Clip.z, Clip.z - Fade * .7, design.x);
    // 按钮和徽记压在地图上的地方不画线。
    float h = texture(Sampler0, design / vec2(1920., 1080.)).r;
    a *= 1. - clamp(smoothstep(.485, .455, h) + smoothstep(.512, .535, h), 0., 1.);
    vec2 d = design - Light;
    fragColor = vec4(Colour.rgb * (.42 + .75 * exp(-dot(d, d) / 420000.)), a);
}
