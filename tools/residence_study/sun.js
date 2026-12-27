"use strict";

// 街坊的阴影单独计算。切换新旧稿只换一张小深度图，整城和街坊互相投影。
function sunlight(plots) {
  const lightDir = new THREE.Vector3(.74, 1, .42).normalize();
  const depth = new THREE.MeshDepthMaterial({side:THREE.DoubleSide});
  const targets = [];

  function capture(group, center, radius, resolution) {
    const pixels = Math.min(resolution, renderer.capabilities.maxTextureSize);
    const target = new THREE.WebGLRenderTarget(pixels, pixels, {stencilBuffer:false});
    target.depthTexture = new THREE.DepthTexture(pixels, pixels, THREE.UnsignedIntType);
    targets.push(target);
    const light = new THREE.OrthographicCamera(-radius, radius, radius, -radius, 1, 2*radius+1);
    light.position.copy(center).addScaledVector(lightDir, radius+1);
    light.lookAt(center);
    const stage = new THREE.Scene();
    stage.overrideMaterial = depth;
    stage.add(group);
    renderer.setRenderTarget(target);
    renderer.render(stage, light);
    renderer.setRenderTarget(null);
    stage.remove(group);
    const matrix = new THREE.Matrix4().multiplyMatrices(light.projectionMatrix, light.matrixWorldInverse);
    return {matrix, texture:target.depthTexture, step:1/pixels};
  }

  const bounds = model.userData.bounds;
  const city = capture(model, bounds.getCenter(new THREE.Vector3()),
    bounds.getSize(new THREE.Vector3()).length()/2+2, 3072);
  scene.add(model);
  const [x,y,z] = town.origin;
  const [w,d] = town.lot;
  const center = new THREE.Vector3(x+w/2, y+5, z+d/2);
  const lots = plots.map(({plot}) => capture(plot, center, 56, 1280));
  depth.dispose();

  const uniforms = {
    cityLight: {value:city.matrix}, lotLight: {value:lots[0].matrix},
    cityMap:{value:city.texture}, lotMap:{value:lots[0].texture},
    cityStep:{value:city.step}, lotStep:{value:lots[0].step}
  };
  // 复用整块表面、街铺、雕面和其他营造件各自的采样程序，统一在城内坐标计算光照。
  function illuminate(group) {
    const materials = new Set();
    group.traverse(part => { if (part.isMesh) materials.add(part.material); });
    for (const material of materials) {
      Object.assign(material.uniforms, uniforms);
      material.vertexShader = `
        #define main surfaceVertex
        ${material.vertexShader}
        #undef main
        uniform mat4 cityLight, lotLight;
        varying vec3 cityPos, lotPos, worldPos;
        void main() {
          surfaceVertex();
          vec4 p = modelMatrix * vec4(position,1.);
          cityPos = (cityLight*p).xyz*.5+.5;
          lotPos = (lotLight*p).xyz*.5+.5;
          worldPos = p.xyz;
        }`;
      material.fragmentShader = `
        #define main surfaceColor
        ${material.fragmentShader}
        #undef main
        varying vec3 cityPos, lotPos, worldPos;
        uniform sampler2D cityMap, lotMap;
        uniform float cityStep, lotStep;
        float sun(sampler2D depths, vec3 p, float pixel) {
          if (any(lessThan(p,vec3(0.))) || any(greaterThan(p, vec3(1.)))) return 1.;
          vec2 delta = pixel*vec2(.72,.29);
          vec2 other = vec2(delta.y,-delta.x);
          vec4 d = vec4(texture2D(depths,p.xy+delta).r, texture2D(depths,p.xy-delta).r,
                        texture2D(depths,p.xy+other).r, texture2D(depths,p.xy-other).r);
          return dot(smoothstep(vec4(p.z-1.5*pixel),vec4(p.z-.48*pixel),d),vec4(.25));
        }
        void main() {
          surfaceColor();
          float lit = min(sun(cityMap,cityPos,cityStep), sun(lotMap,lotPos,lotStep));
          // 雪面在日照下仍保留原贴图的浅蓝纹理。
          float white = min(gl_FragColor.r,min(gl_FragColor.g,gl_FragColor.b));
          vec3 daylight = mix(vec3(1.14,1.105,1.05),vec3(1.),smoothstep(.83,.96,white));
          vec3 light = mix(vec3(.70,.77,.88),daylight,lit);
          vec3 color = gl_FragColor.rgb*light;
          float mist = smoothstep(110.,500.,distance(cameraPosition,worldPos)) *
                       (1.-smoothstep(85.,300.,cameraPosition.y));
          gl_FragColor.rgb = mix(color,vec3(.81,.87,.91),.45*mist);
        }`;
    }
  }
  illuminate(model);
  for (const {plot} of plots) illuminate(plot);
  return {
    change(index) { uniforms.lotMap.value = lots[index].texture; },
    dispose() { for (const target of targets) target.dispose(); }
  };
}
