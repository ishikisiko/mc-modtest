#version 150

// 舆图上的线。Position 是图上坐标和沿线长度，UV0 是朝两侧的单位法线。
in vec3 Position;
in vec2 UV0;
uniform vec4 View, Frame;
uniform vec2 Centre;
uniform float Width;
out vec2 design, world;
out float along, side;

void main() {
    int corner = gl_VertexID & 3;
    float reach = Width * .5 + .8;
    world = Position.xy;
    design = (Position.xy - View.xy) * View.z + Centre + UV0 * reach;
    along = Position.z * View.z;
    side = (corner == 0 || corner == 3 ? 1. : -1.) * reach;
    gl_Position = vec4((design.x - Frame.x) / Frame.z * 2. - 1., 1. - (design.y - Frame.y) / Frame.w * 2., 0., 1.);
}
