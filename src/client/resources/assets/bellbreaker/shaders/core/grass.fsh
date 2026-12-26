#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec3 vLit;
layout(location = 1) in vec4 vAir;
layout(location = 0) out vec4 fragColor;
void main() {
    fragColor = vec4(vLit * vAir.a + vAir.rgb, 1.0);
}
