package singularity.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import singularity.Singularity;
import singularity.client.world.Baked;
import singularity.client.world.Canyon;
import singularity.client.world.Mesh;

/** Draws a {@link Scene} over the game's main target: world, then light, then lens. */
public final class Renderer {
	private static final RenderPassLayout WORLD = RenderPassLayout.simple("Singularity world", GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT);
	private static final RenderPassLayout LIGHT = RenderPassLayout.simple("Singularity light", GpuFormat.RGBA16_FLOAT);
	private static final int FRAME_FLOATS = 16 * 2 + 4 * (9 + 4 + 12 + 8 + 8 + 2);
	private static final float NEAR = 0.12f, FAR = 9000;
	/** Colour blends, but the distance stored in alpha survives. */
	private static final BlendFunction OVER = new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);
	private static final BlendFunction PREMULTIPLIED = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);

	private static final String[] SKY = {"SkyTex", "NoiseTex"}, STONE = {"SkyTex", "NoiseTex", "RockTex", "RockNormal", "GroundTex", "GroundNormal"};

	private static RenderPipeline.Builder base(String name, String vertex, String fragment, String... samplers) {
		BindGroupLayout.Builder layout = BindGroupLayout.builder().withUniform("Frame", UniformType.UNIFORM_BUFFER);
		for (String s : samplers) layout.withUniform(s, UniformType.COMBINED_IMAGE_SAMPLER);
		return RenderPipeline.builder().withLocation(Singularity.id("pipeline/" + name)).withVertexShader(Singularity.id("core/" + vertex))
			.withFragmentShader(Singularity.id("core/" + fragment)).withBindGroupLayout(layout.build())
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withColorTargetState(ColorTargetState.DEFAULT);
	}

	private static RenderPipeline solid(String name, String fragment, VertexFormat instances, boolean cull, String[] samplers, String... defines) {
		RenderPipeline.Builder b = base(name, "solid", fragment, samplers).withVertexBinding(0, Gpu.MESH).withDepthStencilState(DepthStencilState.DEFAULT).withCull(cull);
		if (instances != null) b.withVertexBinding(1, instances).withShaderDefine("INSTANCED");
		for (String d : defines) b.withShaderDefine(d);
		return b.build();
	}

	private static final RenderPipeline TERRAIN = solid("terrain", "rock", null, true, STONE);
	private static final RenderPipeline MOUNTAINS = solid("mountains", "rock", null, true, STONE, "FAR");
	private static final RenderPipeline ROCK = solid("rock", "rock", Gpu.INSTANCE, true, STONE);
	private static final RenderPipeline HULL = solid("hull", "hull", Gpu.INSTANCE, true, SKY);
	private static final RenderPipeline HERO = solid("hero", "hull", Gpu.INSTANCE, true, SKY, "HERO");
	private static final RenderPipeline CLOTH = solid("cloth", "hull", null, false, SKY, "HERO", "CLOTH");
	private static final RenderPipeline VOXEL = solid("voxel", "voxel", Gpu.INSTANCE, true, SKY);
	private static final RenderPipeline GRASS = base("grass", "grass", "grass", SKY).withVertexBinding(0, Gpu.MESH).withVertexBinding(1, Gpu.TUFT)
		.withDepthStencilState(DepthStencilState.DEFAULT).withCull(false).build();
	private static final RenderPipeline WATER = base("water", "solid", "water", SKY).withVertexBinding(0, Gpu.MESH)
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).withColorTargetState(new ColorTargetState(OVER)).build();
	private static final RenderPipeline PARTICLES = base("particles", "particle", "particle", SKY).withVertexBinding(0, Gpu.PARTICLE)
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).withColorTargetState(new ColorTargetState(PREMULTIPLIED)).build();
	private static final RenderPipeline SKY_PASS = base("sky", "screen", "sky", SKY).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).build();
	private static final RenderPipeline SPACE_PASS = base("space", "screen", "sky", SKY).withShaderDefine("SPACE")
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).build();
	private static final RenderPipeline BRIGHT = base("bright", "screen", "blur", "SourceTex").withShaderDefine("DOWN").withShaderDefine("FIRST").withCull(false).build();
	private static final RenderPipeline DOWN = base("down", "screen", "blur", "SourceTex").withShaderDefine("DOWN").withCull(false).build();
	private static final RenderPipeline UP = base("up", "screen", "blur", "SourceTex").withCull(false).withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)).build();
	private static final RenderPipeline SHAFTS = base("shafts", "screen", "shafts", "SourceTex").withCull(false).build();
	private static final RenderPipeline COMPOSITE = base("composite", "screen", "composite", "SceneTex", "BloomTex", "WideTex", "ShaftTex").withCull(false).build();

	private static final int BLOOM_LEVELS = 6;
	private static CompletableFuture<Map<String, Gpu.Pixels>> pixels;

	private final Map<String, GpuTextureView> textures = new HashMap<>();
	private final Map<String, Gpu.StaticMesh> meshes = new HashMap<>();
	private final Gpu.Stream frame = new Gpu.Stream("frame", GpuBuffer.USAGE_UNIFORM, FRAME_FLOATS);
	private final Gpu.Stream instances = new Gpu.Stream("instances", GpuBuffer.USAGE_VERTEX, 16 * 512);
	private final Gpu.Stream particles = new Gpu.Stream("particles", GpuBuffer.USAGE_VERTEX, 12 * 1024);
	private final Gpu.Stream clothVertices = new Gpu.Stream("cloth", GpuBuffer.USAGE_VERTEX, 5 * 512);
	private final Gpu.Stream clothIndices = new Gpu.Stream("cloth indices", GpuBuffer.USAGE_INDEX, 4096);
	private final List<Gpu.StaticMesh> terrain = new ArrayList<>();
	private final List<GpuBuffer> grass = new ArrayList<>();
	private final float[][] planes = new float[4][4];
	private final Matrix4f viewProj = new Matrix4f(), inverse = new Matrix4f();
	private Baked world;
	private GpuSampler repeat, clamp;
	private Gpu.Target colour, depth, shafts;
	private final Gpu.Target[] bloom = new Gpu.Target[BLOOM_LEVELS];
	private GpuBuffer frameBuffer;
	private int uploadStep;
	/** Fraction of the window's resolution the world is drawn at. */
	private float scale;

	public static synchronized void preload() {
		if (pixels != null) return;
		pixels = CompletableFuture.supplyAsync(() -> {
			Map<String, Gpu.Pixels> m = new HashMap<>();
			String[][] files = {{"SkyTex", "sky.jpg"}, {"NoiseTex", "noise.png"}, {"RockTex", "rock_albedo.jpg"}, {"RockNormal", "rock_normal.jpg"},
				{"GroundTex", "ground_albedo.jpg"}, {"GroundNormal", "ground_normal.jpg"}};
			for (String[] f : files) m.put(f[0], Gpu.Pixels.load(f[1]));
			return m;
		});
	}

	/** Uploads a little per call so the screen never freezes. True once everything is on the GPU. */
	public boolean prepare() {
		preload();
		if (uploadStep == 0) {
			if (!pixels.isDone()) return false;
			repeat = Gpu.device().createSampler(AddressMode.REPEAT, AddressMode.REPEAT, FilterMode.LINEAR, FilterMode.LINEAR,
				Math.min(4, Gpu.device().getDeviceInfo().limits().maxAnisotropy()), OptionalDouble.empty());
			clamp = Gpu.device().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.of(0));
			uploadStep = 1;
		}
		Map<String, Gpu.Pixels> loaded = pixels.join();
		for (var e : loaded.entrySet()) {
			if (textures.containsKey(e.getKey())) continue;
			textures.put(e.getKey(), e.getValue().upload(e.getKey()));
			return false;
		}
		if (!Baked.start().isDone()) return false;
		if (world == null) {
			world = Baked.start().join();
			meshes.put("water", new Gpu.StaticMesh("water", world.water));
			meshes.put("far", new Gpu.StaticMesh("mountains", world.far));
			meshes.put("tuft", new Gpu.StaticMesh("grass", tuft()));
			meshes.put("voxel", new Gpu.StaticMesh("voxel", cube()));
			for (int i = 0; i < world.boulders.length; i++) meshes.put("rock/" + i, new Gpu.StaticMesh("boulder", world.boulders[i]));
			world.models.forEach((k, m) -> meshes.put(k, new Gpu.StaticMesh(k, m)));
			for (Baked.Grass g : world.grass) {
				java.nio.ByteBuffer b = java.nio.ByteBuffer.allocateDirect(g.count() * 32).order(java.nio.ByteOrder.nativeOrder());
				b.asFloatBuffer().put(g.data(), 0, g.count() * 8);
				grass.add(Gpu.device().createBuffer(() -> "Singularity grass cell", GpuBuffer.USAGE_VERTEX, b));
			}
			return false;
		}
		for (int n = 0; n < 4 && terrain.size() < world.terrain.size(); n++) terrain.add(new Gpu.StaticMesh("terrain", world.terrain.get(terrain.size()).mesh()));
		return terrain.size() == world.terrain.size();
	}

	/** Draws one of everything out of sight, so no shader has to compile in the middle of a shot. */
	public void rehearse(RenderTarget main) {
		Scene s = new Scene();
		Matrix4f far = new Matrix4f().translation(0, -500, 0);
		for (String mesh : new String[] {"hero/head", "voxel", "monolith", "rock/0"}) s.batch(mesh).add(far, 1, 1, 1, 0);
		for (Scene.Mode mode : new Scene.Mode[] {Scene.Mode.SPACE, Scene.Mode.WORLD}) {
			s.mode = mode;
			s.camera.set(0, 110, 0);
			s.particleFloats = 0;
			s.particle(0, -500, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0);
			if (s.cloth.indices == 0) Cloth.sample(s.cloth);
			render(s, main);
		}
	}

	private static Mesh tuft() {
		Mesh m = new Mesh(64, 128);
		for (int b = 0; b < 7; b++) {
			float a = b * 2.4f, r = 0.05f + 0.11f * (b * 0.618f % 1), ox = (float) Math.cos(a) * r, oz = (float) Math.sin(a) * r;
			float lean = 0.25f + 0.3f * (b * 0.37f % 1), tall = 0.65f + 0.35f * (b * 0.71f % 1), w = 0.022f;
			float dx = (float) Math.cos(a + 0.6f), dz = (float) Math.sin(a + 0.6f);
			int base = m.verts;
			for (int s = 0; s <= 3; s++) {
				float t = s / 3f, bow = lean * t * t, half = w * (1 - t * 0.9f);
				for (int e = -1; e <= 1; e += 2) {
					int v = m.vert(ox + dx * bow - dz * half * e, tall * t, oz + dz * bow + dx * half * e);
					m.normal(v, dx, 0.35f, dz);
				}
			}
			for (int s = 0; s < 3; s++) {
				int v = base + s * 2;
				m.tri(v, v + 1, v + 2);
				m.tri(v + 1, v + 3, v + 2);
			}
		}
		return m;
	}

	private static Mesh cube() {
		Mesh m = new Mesh(24, 36);
		for (int f = 0; f < 6; f++) {
			int axis = f / 2;
			float s = f % 2 == 0 ? 1 : -1;
			int base = m.verts;
			for (int c = 0; c < 4; c++) {
				float u = (c == 1 || c == 2 ? 1 : -1) * 0.5f, v = (c >= 2 ? 1 : -1) * 0.5f;
				int n = axis == 0 ? m.vert(s * 0.5f, u * s, v) : axis == 1 ? m.vert(v, s * 0.5f, u * s) : m.vert(u * s, v, s * 0.5f);
				m.normal(n, axis == 0 ? s : 0, axis == 1 ? s : 0, axis == 2 ? s : 0);
				m.data(n, u + 0.5f, v + 0.5f, 0, 0);
			}
			m.tri(base, base + 1, base + 2);
			m.tri(base, base + 2, base + 3);
		}
		return m;
	}

	public void setScale(float scale) {
		this.scale = scale;
	}

	public String describe() {
		return colour == null ? "" : colour.width + "x" + colour.height;
	}

	private void resize(RenderTarget main) {
		// A very dense screen gains nothing here, so cap the pixel count before scaling.
		float cap = Math.min(1, (float) Math.sqrt(2_304_000.0 / ((double) main.width * main.height)));
		int w = Math.max(64, Math.round(main.width * cap * scale)), h = Math.max(64, Math.round(main.height * cap * scale));
		if (colour != null && colour.width == w && colour.height == h) return;
		closeTargets();
		colour = new Gpu.Target("scene", GpuFormat.RGBA16_FLOAT, w, h);
		depth = new Gpu.Target("depth", GpuFormat.D32_FLOAT, w, h);
		for (int i = 0; i < BLOOM_LEVELS; i++) bloom[i] = new Gpu.Target("bloom", GpuFormat.RGBA16_FLOAT, w >> i + 1, h >> i + 1);
		shafts = new Gpu.Target("shafts", GpuFormat.RGBA16_FLOAT, w / 4, h / 4);
	}

	private void closeTargets() {
		if (colour == null) return;
		colour.close();
		depth.close();
		shafts.close();
		for (Gpu.Target t : bloom) t.close();
		colour = null;
	}

	public void render(Scene s, RenderTarget main) {
		if (s.mode == Scene.Mode.BLACK || s.black >= 0.999f) {
			Gpu.encoder().clearColorTexture(main.getColorTexture(), new Vector4f(0, 0, 0, 1));
			return;
		}
		resize(main);
		float aspect = main.width / (float) main.height;
		uploadFrame(s, aspect);

		instances.begin();
		Map<String, int[]> ranges = new HashMap<>();
		s.batches.forEach((name, b) -> {
			if (b.size == 0) return;
			ranges.put(name, new int[] {instances.data.position() / 16, b.count()});
			instances.reserve(b.size);
			instances.data.put(b.f, 0, b.size);
		});
		GpuBuffer instanceBuffer = instances.upload();
		particles.begin();
		particles.reserve(s.particleFloats);
		particles.data.put(s.particles, 0, s.particleFloats);
		GpuBuffer particleBuffer = particles.upload();
		GpuBuffer clothV = null, clothI = null;
		if (s.cloth.indices > 0) {
			clothVertices.begin();
			clothVertices.reserve(s.cloth.floats);
			clothVertices.data.put(s.cloth.v, 0, s.cloth.floats);
			clothV = clothVertices.upload();
			clothIndices.begin();
			clothIndices.reserve(s.cloth.indices);
			for (int i = 0; i < s.cloth.indices; i++) clothIndices.data.put(Float.intBitsToFloat(s.cloth.i[i]));
			clothI = clothIndices.upload();
		}

		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Singularity world", WORLD, colour.view, Optional.of(new Vector4f(0, 0, 0, FAR)), depth.view, OptionalDouble.of(0))) {
			if (ranges.keySet().stream().anyMatch(k -> k.startsWith("hero/"))) {
				bind(pass, HERO, SKY);
				ranges.forEach((k, r) -> { if (k.startsWith("hero/")) instanced(pass, k.substring(5), instanceBuffer, r); });
			}
			if (clothI != null) {
				bind(pass, CLOTH, SKY);
				pass.setVertexBuffer(0, clothV.slice());
				pass.setIndexBuffer(clothI, IndexType.INT);
				pass.drawIndexed(s.cloth.indices, 1, 0, 0, 0);
			}
			if (ranges.containsKey("voxel")) {
				bind(pass, VOXEL, SKY);
				instanced(pass, "voxel", instanceBuffer, ranges.get("voxel"));
			}
			bind(pass, HULL, SKY);
			ranges.forEach((k, r) -> { if (!k.startsWith("hero/") && !k.startsWith("rock/") && !k.equals("voxel")) instanced(pass, k, instanceBuffer, r); });
			bind(pass, ROCK, STONE);
			ranges.forEach((k, r) -> { if (k.startsWith("rock/")) instanced(pass, k, instanceBuffer, r); });
			if (s.mode == Scene.Mode.WORLD) {
				drawLand(pass, s);
				bind(pass, SKY_PASS, SKY);
				pass.draw(3, 1, 0, 0);
				bind(pass, WATER, SKY);
				meshes.get("water").draw(pass, 1, 0);
			} else {
				bind(pass, SPACE_PASS, SKY);
				pass.draw(3, 1, 0, 0);
			}
			if (s.particleFloats > 0) {
				bind(pass, PARTICLES, SKY);
				pass.setVertexBuffer(0, particleBuffer.slice());
				pass.draw(6, s.particleFloats / 12, 0, 0);
			}
		}
		for (int i = 0; i < BLOOM_LEVELS; i++) blit(i == 0 ? BRIGHT : DOWN, bloom[i], i == 0 ? colour : bloom[i - 1], true);
		blit(SHAFTS, shafts, bloom[0], true);
		for (int i = BLOOM_LEVELS - 1; i > 0; i--) blit(UP, bloom[i - 1], bloom[i], false);

		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Singularity lens", RenderPassLayouts.COLOR_ONLY, main.getColorTextureView(), Optional.empty())) {
			bind(pass, COMPOSITE);
			pass.setUniform("SceneTex", colour.view, clamp);
			pass.setUniform("BloomTex", bloom[0].view, clamp);
			pass.setUniform("WideTex", bloom[3].view, clamp);
			pass.setUniform("ShaftTex", shafts.view, clamp);
			pass.draw(3, 1, 0, 0);
		}
	}

	private void drawLand(RenderPass pass, Scene s) {
		bind(pass, TERRAIN, STONE);
		for (int i = 0; i < terrain.size(); i++) {
			Baked.Tile t = world.terrain.get(i);
			if (visible(t.x(), t.y(), t.z(), t.radius())) terrain.get(i).draw(pass, 1, 0);
		}
		bind(pass, GRASS, SKY);
		Gpu.StaticMesh tuft = meshes.get("tuft");
		for (int i = 0; i < grass.size(); i++) {
			Baked.Grass g = world.grass.get(i);
			float d = s.camera.distance(g.x(), g.y(), g.z());
			if (d > 70 + g.radius() || !visible(g.x(), g.y(), g.z(), g.radius() + 4)) continue;
			// Fewer tufts further away; they are stored in random order.
			int count = Math.round(g.count() * Math.clamp(1.35f - d / 62, 0.25f, 1f));
			pass.setVertexBuffer(1, grass.get(i).slice());
			tuft.draw(pass, count, 0);
		}
		bind(pass, MOUNTAINS, STONE);
		meshes.get("far").draw(pass, 1, 0);
	}

	private void instanced(RenderPass pass, String mesh, GpuBuffer buffer, int[] range) {
		pass.setVertexBuffer(1, buffer.slice(range[0] * 64L, range[1] * 64L));
		meshes.get(mesh).draw(pass, range[1], 0);
	}

	private void bind(RenderPass pass, RenderPipeline pipeline, String... samplers) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		pass.setUniform("Frame", frameBuffer.slice(0, FRAME_FLOATS * 4L));
		for (String t : samplers) pass.setUniform(t, textures.get(t), repeat);
	}

	private void blit(RenderPipeline pipeline, Gpu.Target to, Gpu.Target from, boolean clear) {
		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Singularity blur", LIGHT, to.view, clear ? Optional.of(new Vector4f()) : Optional.empty())) {
			bind(pass, pipeline);
			pass.setUniform("SourceTex", from.view, clamp);
			pass.draw(3, 1, 0, 0);
		}
	}

	private boolean visible(float x, float y, float z, float r) {
		for (float[] p : planes) if (p[0] * x + p[1] * y + p[2] * z + p[3] < -r) return false;
		return true;
	}

	private void uploadFrame(Scene s, float aspect) {
		boolean zeroToOne = Gpu.device().getDeviceInfo().isZZeroToOne();
		Vector3f target = new Vector3f(s.camera).add(s.forward);
		// Near and far are swapped: depth runs backwards for precision, like the rest of the game.
		viewProj.setPerspective((float) Math.toRadians(s.fov), aspect, FAR, NEAR, zeroToOne).lookAt(s.camera, target, s.up);
		viewProj.invert(inverse);
		for (int i = 0; i < 4; i++) {
			float sign = i % 2 == 0 ? 1 : -1;
			Vector4f row = viewProj.getRow(i / 2, new Vector4f()), w = viewProj.getRow(3, new Vector4f());
			w.add(row.mul(sign));
			float l = (float) Math.sqrt(w.x * w.x + w.y * w.y + w.z * w.z);
			planes[i] = new float[] {w.x / l, w.y / l, w.z / l, w.w / l};
		}
		frame.begin();
		FloatBuffer f = frame.data;
		viewProj.get(f);
		f.position(16);
		inverse.get(f);
		f.position(32);
		f.put(s.camera.x).put(s.camera.y).put(s.camera.z).put(s.time);
		f.put(Canyon.SUN.x).put(Canyon.SUN.y).put(Canyon.SUN.z).put(s.sun);
		f.put(Canyon.SUN_YAW).put(s.flash).put(s.ambient).put(s.fog);
		f.put(s.hole.x).put(s.hole.y).put(s.hole.z).put(s.holeDistance);
		f.put(s.holeUp.x).put(s.holeUp.y).put(s.holeUp.z).put(s.holeGlow);
		f.put(colour.width).put(colour.height).put(0).put(s.exposure);
		f.put(s.black).put(s.bars).put(s.saturation).put(s.white);
		f.put(s.slow).put(s.aberration).put(s.speed).put(0.55f);
		// The painted sun sits on the horizon, lower than the light it casts.
		Vector3f sun = new Vector3f((float) Math.cos(Canyon.SUN_YAW), 0.035f, (float) Math.sin(Canyon.SUN_YAW)).mul(5000).add(s.camera);
		Vector4f p = viewProj.transform(new Vector4f(sun, 1));
		float facing = s.mode == Scene.Mode.WORLD ? Math.clamp((sun.sub(s.camera).normalize().dot(s.forward) - 0.15f) * 2.2f, 0f, 1f) : 0;
		f.put(p.x / Math.max(p.w, 1e-3f) * 0.5f + 0.5f).put(p.y / Math.max(p.w, 1e-3f) * 0.5f + 0.5f).put(facing).put(aspect);
		for (int i = 0; i < 4; i++) {
			boolean on = i < s.lensCount;
			f.put(on ? s.lens[i * 4] / aspect * 0.5f + 0.5f : 0).put(on ? s.lens[i * 4 + 1] : 0).put(on ? s.lens[i * 4 + 2] : 0).put(on ? s.lens[i * 4 + 3] : 0);
		}
		put(f, s.occluders, s.occluderCount);
		put(f, s.lights, s.lightCount);
		put(f, s.lightColours, s.lightCount);
		put(f, s.shocks, s.shockCount);
		frameBuffer = frame.upload();
	}

	private static void put(FloatBuffer f, float[] data, int used) {
		for (int i = 0; i < data.length; i++) f.put(i < used * 4 ? data[i] : 0);
	}
}
