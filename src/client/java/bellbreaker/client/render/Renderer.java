package bellbreaker.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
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
import bellbreaker.Bellbreaker;
import bellbreaker.client.world.Baked;
import bellbreaker.world.Canyon;
import bellbreaker.client.world.Mesh;

/** Draws a {@link Scene} over the game's main target: world, then light, then lens. */
public final class Renderer {
	private static final RenderPassLayout WORLD = RenderPassLayout.simple("Bellbreaker world", GpuFormat.RG11B10_FLOAT, GpuFormat.D32_FLOAT);
	private static final RenderPassLayout SHADE = RenderPassLayout.simple("Bellbreaker shadow", GpuFormat.D32_FLOAT);
	private static final RenderPassLayout LIGHT = RenderPassLayout.simple("Bellbreaker light", GpuFormat.RGBA16_FLOAT);
	private static final int FRAME_FLOATS = 16 * 5 + 4 * (14 + 4 + 8 + 8 + 8 + 2 + 2);
	private static final float NEAR = 0.12f, FAR = 9000;
	private static final BlendFunction OVER = new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);
	private static final BlendFunction PREMULTIPLIED = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);

	private static final String[] SKY = {"SkyTex", "NoiseTex"}, OLD = {"SkyTex", "NoiseTex", "OldTex"}, LIT = {"SkyTex", "NoiseTex", "ShadowNearTex", "ShadowFarTex"},
		STONE = {"SkyTex", "NoiseTex", "ShadowNearTex", "ShadowFarTex", "CliffTex", "CliffNormal", "GravelTex", "GravelNormal", "TurfTex", "TurfNormal"};
	private static final int SHADOW_SIZE = 1024;

	private static RenderPipeline.Builder base(String name, String vertex, String fragment, String... samplers) {
		BindGroupLayout.Builder layout = BindGroupLayout.builder().withUniform("Frame", UniformType.UNIFORM_BUFFER);
		for (String s : samplers) layout.withUniform(s, UniformType.COMBINED_IMAGE_SAMPLER);
		return RenderPipeline.builder().withLocation(Bellbreaker.id("pipeline/" + name)).withVertexShader(Bellbreaker.id("core/" + vertex))
			.withFragmentShader(Bellbreaker.id("core/" + fragment)).withBindGroupLayout(layout.build())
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
	private static final RenderPipeline HULL = solid("hull", "hull", Gpu.INSTANCE, true, LIT);
	private static final RenderPipeline HERO = solid("hero", "hull", Gpu.INSTANCE, true, LIT, "HERO");
	private static final RenderPipeline CLOTH = solid("cloth", "cloth", null, false, LIT, "CLOTH");
	private static final RenderPipeline VOXEL = solid("voxel", "voxel", Gpu.INSTANCE, true, OLD);
	private static final RenderPipeline GRASS = base("grass", "grass", "grass", LIT).withVertexBinding(0, Gpu.MESH).withVertexBinding(1, Gpu.TUFT)
		.withDepthStencilState(DepthStencilState.DEFAULT).withCull(false).build();
	private static final RenderPipeline PEBBLES = base("pebbles", "grass", "grass", LIT).withVertexBinding(0, Gpu.MESH).withVertexBinding(1, Gpu.TUFT)
		.withDepthStencilState(DepthStencilState.DEFAULT).withShaderDefine("PEBBLE").build();

	/** Depth only, seen from the sun. */
	private static RenderPipeline shadow(String name, boolean instanced, String... defines) {
		RenderPipeline.Builder b = RenderPipeline.builder().withLocation(Bellbreaker.id("pipeline/" + name)).withVertexShader(Bellbreaker.id("core/shadow"))
			.withFragmentShader(Bellbreaker.id("core/shadow")).withBindGroupLayout(BindGroupLayout.builder().withUniform("Frame", UniformType.UNIFORM_BUFFER).build())
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withVertexBinding(0, Gpu.MESH).withDepthStencilState(DepthStencilState.DEFAULT).withCull(false);
		if (instanced) b.withVertexBinding(1, Gpu.INSTANCE).withShaderDefine("INSTANCED");
		for (String d : defines) b.withShaderDefine(d);
		return b.build();
	}

	private static final RenderPipeline SHADOW = shadow("shadow", true), SHADOW_CLOTH = shadow("shadow_cloth", false), SHADOW_WIDE = shadow("shadow_wide", true, "WIDE");
	private static final RenderPipeline WATER = base("water", "solid", "water", LIT).withVertexBinding(0, Gpu.MESH)
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).withColorTargetState(new ColorTargetState(OVER)).build();
	private static final RenderPipeline PARTICLES = base("particles", "particle", "particle", SKY).withVertexBinding(0, Gpu.PARTICLE)
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).withColorTargetState(new ColorTargetState(PREMULTIPLIED)).build();
	private static final RenderPipeline SKY_PASS = base("sky", "screen", "sky", SKY).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).build();
	private static final RenderPipeline SPACE_PASS = base("space", "screen", "sky", SKY).withShaderDefine("SPACE")
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(false).build();
	private static final RenderPipeline BRIGHT = base("bright", "screen", "blur", "SourceTex", "DepthTex").withShaderDefine("DOWN").withShaderDefine("FIRST").withCull(false).build();
	private static final RenderPipeline DOWN = base("down", "screen", "blur", "SourceTex").withShaderDefine("DOWN").withCull(false).build();
	private static final RenderPipeline UP = base("up", "screen", "blur", "SourceTex").withCull(false).withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)).build();
	private static final RenderPipeline SHAFTS = base("shafts", "screen", "shafts", "SourceTex").withCull(false).build();
	private static final RenderPipeline RESOLVE = base("resolve", "screen", "resolve", "SceneTex", "DepthTex", "HistoryTex").withCull(false).build();
	private static final RenderPipeline COMPOSITE = base("composite", "screen", "composite", "SceneTex", "BloomTex", "WideTex", "ShaftTex").withCull(false).build();

	private static final int BLOOM_LEVELS = 5;
	private static CompletableFuture<Map<String, Gpu.Pixels>> pixels;

	private final Map<String, GpuTextureView> textures = new HashMap<>();
	private final Map<String, Gpu.StaticMesh> meshes = new HashMap<>();
	private final Gpu.Stream frame = new Gpu.Stream("frame", GpuBuffer.USAGE_UNIFORM, FRAME_FLOATS);
	private final Gpu.Stream instances = new Gpu.Stream("instances", GpuBuffer.USAGE_VERTEX, 16 * 512);
	private final Gpu.Stream particles = new Gpu.Stream("particles", GpuBuffer.USAGE_VERTEX, 12 * 1024);
	private final Gpu.Stream clothVertices = new Gpu.Stream("cloth", GpuBuffer.USAGE_VERTEX, 5 * 512);
	private final Gpu.Stream clothIndices = new Gpu.Stream("cloth indices", GpuBuffer.USAGE_INDEX, 4096);
	private final List<Gpu.StaticMesh> terrain = new ArrayList<>(), coarse = new ArrayList<>();
	private final List<GpuBuffer> grass = new ArrayList<>(), pebbles = new ArrayList<>();
	private final List<float[]> order = new ArrayList<>();
	private final float[][] planes = new float[4][4];
	private final Matrix4f viewProj = new Matrix4f(), inverse = new Matrix4f();
	private Baked world;
	private GpuSampler repeat, clamp, point;
	private Gpu.Target colour, depth, shafts, shadowNear, shadowFar;
	/** The finished picture before the lens, this frame's and the last one's. */
	private final Gpu.Target[] history = new Gpu.Target[2];
	private int turn, frames;
	private boolean fresh = true;
	private final Matrix4f clean = new Matrix4f(), before = new Matrix4f(), light = new Matrix4f();
	private final Matrix4f[] shadows = {new Matrix4f(), new Matrix4f()};
	private final Vector3f lastBody = new Vector3f(), lastCamera = new Vector3f();
	private Scene.Mode lastMode;
	private final Gpu.Target[] bloom = new Gpu.Target[BLOOM_LEVELS];
	private GpuBuffer frameBuffer;
	private int uploadStep;
	/** Fraction of the window's resolution the world is drawn at. */
	private float scale;

	public static synchronized void preload() {
		if (pixels != null) return;
		pixels = CompletableFuture.supplyAsync(() -> {
			Map<String, Gpu.Pixels> m = new HashMap<>();
			String[][] files = {{"SkyTex", "sky.jpg"}, {"NoiseTex", "noise.png"}, {"CliffTex", "cliff_albedo.jpg"}, {"CliffNormal", "cliff_normal.jpg"},
				{"GravelTex", "gravel_albedo.jpg"}, {"GravelNormal", "gravel_normal.jpg"}, {"TurfTex", "turf_albedo.jpg"}, {"TurfNormal", "turf_normal.jpg"}};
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
			point = Gpu.device().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, 1, OptionalDouble.of(0));
			shadowNear = new Gpu.Target("shadow", GpuFormat.D32_FLOAT, SHADOW_SIZE, SHADOW_SIZE);
			shadowFar = new Gpu.Target("wide shadow", GpuFormat.D32_FLOAT, SHADOW_SIZE, SHADOW_SIZE);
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
			Mesh stone = bellbreaker.client.world.Models.pebble();
			meshes.put("pebble", new Gpu.StaticMesh("pebble", stone));
			meshes.put("pebble~1", new Gpu.StaticMesh("pebble", stone.simplify(stone.edge() * 2)));
			meshes.put("voxel", new Gpu.StaticMesh("voxel", cube()));
			textures.put("OldTex", Gpu.Pixels.of(128, 16, bellbreaker.client.world.OldWorld.tiles()).upload("OldTex"));
			Mesh[] pieces = bellbreaker.client.world.OldWorld.pieces();
			for (int i = 0; i < pieces.length; i++) meshes.put("keep/" + i, new Gpu.StaticMesh("keepsake", pieces[i]));
			for (int i = 0; i < world.boulders.length; i++) meshes.put("rock/" + i, new Gpu.StaticMesh("boulder", world.boulders[i]));
			world.models.forEach((k, m) -> meshes.put(k, new Gpu.StaticMesh(k, m)));
			world.coarse.forEach((k, m) -> meshes.put(k, new Gpu.StaticMesh(k, m)));
			for (Baked.Grass g : world.grass) grass.add(cell(g));
			for (Baked.Grass g : world.pebbles) pebbles.add(cell(g));
			return false;
		}
		for (int n = 0; n < 4 && terrain.size() < world.terrain.size(); n++) {
			coarse.add(new Gpu.StaticMesh("terrain", world.terrain.get(terrain.size()).coarse()));
			terrain.add(new Gpu.StaticMesh("terrain", world.terrain.get(terrain.size()).mesh()));
		}
		return terrain.size() == world.terrain.size();
	}

	private static GpuBuffer cell(Baked.Grass g) {
		java.nio.ByteBuffer b = java.nio.ByteBuffer.allocateDirect(g.count() * 32).order(java.nio.ByteOrder.nativeOrder());
		b.asFloatBuffer().put(g.data(), 0, g.count() * 8);
		return Gpu.device().createBuffer(() -> "Bellbreaker ground cover", GpuBuffer.USAGE_VERTEX, b);
	}

	/** Draws one of everything out of sight, so no shader has to compile in the middle of a shot. */
	public void rehearse(RenderTarget main) {
		Scene s = new Scene();
		Matrix4f far = new Matrix4f().translation(0, -500, 0);
		for (String mesh : new String[] {"hero/head", "voxel", "bell", "strider", "rock/0"}) s.batch(mesh).add(far, 1, 1, 1, 0);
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
		for (int b = 0; b < 11; b++) {
			float a = b * 2.4f, r = 0.04f + 0.3f * (b * 0.618f % 1), ox = (float) Math.cos(a) * r, oz = (float) Math.sin(a) * r;
			float lean = 0.15f + 0.6f * (b * 0.37f % 1), tall = 0.45f + 0.55f * (b * 0.71f % 1), w = 0.02f;
			float dx = (float) Math.cos(a + 0.6f), dz = (float) Math.sin(a + 0.6f);
			int base = m.verts;
			for (int s = 0; s <= 2; s++) {
				float t = s / 2f, bow = lean * t * t, half = w * (1 - t * 0.9f);
				for (int e = -1; e <= 1; e += 2) {
					int v = m.vert(ox + dx * bow - dz * half * e, tall * t, oz + dz * bow + dx * half * e);
					m.normal(v, dx, 0.35f, dz);
				}
			}
			for (int s = 0; s < 2; s++) {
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
				// Across and up the face, whichever way it looks.
				if (axis == 0) m.data(n, v + 0.5f, u * s + 0.5f, 0, 0);
				else m.data(n, u * s + 0.5f, v + 0.5f, 0, 0);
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
		// Beyond this many pixels nobody can see the difference on a laptop screen.
		float cap = Math.min(1, (float) Math.sqrt(2_304_000.0 / ((double) main.width * main.height)));
		int fw = Math.max(64, Math.round(main.width * cap)), fh = Math.max(64, Math.round(main.height * cap));
		if (history[0] == null || history[0].width != fw || history[0].height != fh) {
			for (int i = 0; i < 2; i++) {
				if (history[i] != null) history[i].close();
				history[i] = new Gpu.Target("picture", GpuFormat.RGBA16_FLOAT, fw, fh);
			}
			for (int i = 0; i < BLOOM_LEVELS; i++) {
				if (bloom[i] != null) bloom[i].close();
				bloom[i] = new Gpu.Target("bloom", GpuFormat.RGBA16_FLOAT, fw >> i + 2, fh >> i + 2);
			}
			if (shafts != null) shafts.close();
			shafts = new Gpu.Target("shafts", GpuFormat.RGBA16_FLOAT, fw / 6, fh / 6);
			fresh = true;
		}
		int w = Math.max(64, Math.round(fw * scale)), h = Math.max(64, Math.round(fh * scale));
		if (colour != null && colour.width == w && colour.height == h) return;
		if (colour != null) {
			colour.close();
			depth.close();
		}
		colour = new Gpu.Target("scene", GpuFormat.RG11B10_FLOAT, w, h);
		depth = new Gpu.Target("depth", GpuFormat.D32_FLOAT, w, h);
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
		boolean wide = s.shadowReach > 0;
		float pixel = 2 * (float) Math.tan(Math.toRadians(s.fov) / 2) / colour.height;
		Map<String, int[]> ranges = sort(s, k -> true, (x, y, z, r) -> visible(x, y, z, r) ? 2.2f * pixel * Math.max(0.1f, s.camera.distance(x, y, z) - r) : 0);
		Map<String, int[]> nearCast = sort(s, k -> !wide || !s.distant(k), (x, y, z, r) -> casts(shadows[0], x, y, z, r, 15) ? 0.07f : 0);
		Map<String, int[]> farCast = wide ? sort(s, s::distant, (x, y, z, r) -> casts(shadows[1], x, y, z, r, s.shadowReach) ? s.shadowReach * 0.005f : 0) : Map.of();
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

		castShadows(shadowNear, nearCast, instanceBuffer, SHADOW, clothV, clothI, s.cloth.indices);
		if (wide) castShadows(shadowFar, farCast, instanceBuffer, SHADOW_WIDE, null, null, 0);

		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Bellbreaker world", WORLD, colour.view, Optional.of(new Vector4f(0, 0, 0, 1)), depth.view, OptionalDouble.of(0))) {
			if (ranges.keySet().stream().anyMatch(k -> k.startsWith("hero/"))) {
				bind(pass, HERO, LIT);
				ranges.forEach((k, r) -> { if (k.startsWith("hero/")) instanced(pass, k.substring(5), instanceBuffer, r); });
			}
			if (clothI != null) {
				bind(pass, CLOTH, LIT);
				pass.setVertexBuffer(0, clothV.slice());
				pass.setIndexBuffer(clothI, IndexType.INT);
				pass.drawIndexed(s.cloth.indices, 1, 0, 0, 0);
			}
			if (ranges.keySet().stream().anyMatch(Renderer::old)) {
				bind(pass, VOXEL, OLD);
				ranges.forEach((k, r) -> { if (old(k)) instanced(pass, k, instanceBuffer, r); });
			}
			bind(pass, HULL, LIT);
			ranges.forEach((k, r) -> { if (!k.startsWith("hero/") && !k.startsWith("rock/") && !old(k)) instanced(pass, k, instanceBuffer, r); });
			bind(pass, ROCK, STONE);
			ranges.forEach((k, r) -> { if (k.startsWith("rock/")) instanced(pass, k, instanceBuffer, r); });
			if (s.mode == Scene.Mode.WORLD) {
				drawLand(pass, s);
				bind(pass, SKY_PASS, SKY);
				pass.draw(3, 1, 0, 0);
				bind(pass, WATER, LIT);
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
		Gpu.Target last = history[turn], picture = history[turn ^= 1];
		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Bellbreaker resolve", LIGHT, picture.view, Optional.empty())) {
			bind(pass, RESOLVE);
			pass.setUniform("SceneTex", colour.view, clamp);
			pass.setUniform("DepthTex", depth.view, point);
			pass.setUniform("HistoryTex", last.view, clamp);
			pass.draw(3, 1, 0, 0);
		}
		for (int i = 0; i < BLOOM_LEVELS; i++) blit(i == 0 ? BRIGHT : DOWN, bloom[i], i == 0 ? picture : bloom[i - 1], true);
		blit(SHAFTS, shafts, bloom[0], true);
		for (int i = BLOOM_LEVELS - 1; i > 0; i--) blit(UP, bloom[i - 1], bloom[i], false);

		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Bellbreaker lens", RenderPassLayouts.COLOR_ONLY, main.getColorTextureView(), Optional.empty())) {
			bind(pass, COMPOSITE);
			pass.setUniform("SceneTex", picture.view, clamp);
			pass.setUniform("BloomTex", bloom[0].view, clamp);
			pass.setUniform("WideTex", bloom[2].view, clamp);
			pass.setUniform("ShaftTex", shafts.view, clamp);
			pass.draw(3, 1, 0, 0);
		}
	}

	private interface Detail {
		/** Longest acceptable triangle side in metres for something in this ball, or 0 to leave it out. */
		float at(float x, float y, float z, float radius);
	}

	private final Map<String, Scene.Batch> sorted = new HashMap<>();

	/** Writes the instances one pass needs, each under the lightest mesh that still looks right there. */
	private Map<String, int[]> sort(Scene s, java.util.function.Predicate<String> which, Detail detail) {
		sorted.values().forEach(b -> b.size = 0);
		s.batches.forEach((name, b) -> {
			if (b.size == 0 || !which.test(name)) return;
			String mesh = name.startsWith("hero/") ? name.substring(5) : name;
			Gpu.StaticMesh full = meshes.get(mesh), half = meshes.get(mesh + "~1"), quarter = meshes.get(mesh + "~2");
			for (int o = 0; o < b.size; o += 16) {
				float[] f = b.f;
				float scale = 0;
				for (int c = 0; c < 3; c++) scale = Math.max(scale, f[o + c] * f[o + c] + f[o + 4 + c] * f[o + 4 + c] + f[o + 8 + c] * f[o + 8 + c]);
				scale = (float) Math.sqrt(scale);
				float side = detail.at(f[o + 3], f[o + 7], f[o + 11], full.reach * scale);
				if (side <= 0) continue;
				String key = half == null || half.edge * scale > side ? name : quarter.edge * scale > side ? name + "~1" : name + "~2";
				Scene.Batch to = sorted.computeIfAbsent(key, k -> new Scene.Batch());
				to.grow(16);
				System.arraycopy(f, o, to.f, to.size, 16);
				to.size += 16;
			}
		});
		Map<String, int[]> ranges = new HashMap<>();
		sorted.forEach((name, b) -> {
			if (b.size == 0) return;
			instances.reserve(b.size);
			ranges.put(name, new int[] {instances.data.position() / 16, b.count()});
			instances.data.put(b.f, 0, b.size);
		});
		return ranges;
	}

	private final Vector3f spot = new Vector3f();

	private boolean casts(Matrix4f map, float x, float y, float z, float r, float reach) {
		map.transformPosition(spot.set(x, y, z));
		float m = 0.5f + 0.5f * r / reach;
		return Math.abs(spot.x - 0.5f) < m && Math.abs(spot.y - 0.5f) < m;
	}

	private void castShadows(Gpu.Target to, Map<String, int[]> ranges, GpuBuffer instances, RenderPipeline pipeline, GpuBuffer clothV, GpuBuffer clothI, int clothCount) {
		RenderPassDescriptor.Builder b = RenderPassDescriptor.builder(() -> "Bellbreaker shadow", SHADE);
		b.withAttachment(to.view, 0f);
		try (RenderPass pass = Gpu.encoder().createRenderPass(b.build())) {
			bind(pass, pipeline);
			ranges.forEach((k, r) -> { if (!old(k)) instanced(pass, k.startsWith("hero/") ? k.substring(5) : k, instances, r); });
			if (clothI != null) {
				bind(pass, SHADOW_CLOTH);
				pass.setVertexBuffer(0, clothV.slice());
				pass.setIndexBuffer(clothI, IndexType.INT);
				pass.drawIndexed(clothCount, 1, 0, 0, 0);
			}
		}
	}

	private void drawLand(RenderPass pass, Scene s) {
		bind(pass, TERRAIN, STONE);
		// Nearest first, so whatever they hide is never shaded.
		order.clear();
		for (int i = 0; i < terrain.size(); i++) {
			Baked.Tile t = world.terrain.get(i);
			if (visible(t.x(), t.y(), t.z(), t.radius())) order.add(new float[] {s.camera.distance(t.x(), t.y(), t.z()) - t.radius(), i});
		}
		order.sort((a, b) -> Float.compare(a[0], b[0]));
		for (float[] o : order) (o[0] > 70 ? coarse : terrain).get((int) o[1]).draw(pass, 1, 0);
		bind(pass, GRASS, LIT);
		Gpu.StaticMesh tuft = meshes.get("tuft");
		for (int i = 0; i < grass.size(); i++) {
			Baked.Grass g = world.grass.get(i);
			float d = s.camera.distance(g.x(), g.y(), g.z());
			if (d > 78 + g.radius() || !visible(g.x(), g.y(), g.z(), g.radius() + 4)) continue;
			// Fewer tufts further away; they are stored in random order.
			int count = Math.round(g.count() * Math.clamp(1.3f - d / 72, 0.2f, 1f));
			pass.setVertexBuffer(1, grass.get(i).slice());
			tuft.draw(pass, count, 0);
		}
		bind(pass, PEBBLES, LIT);
		Gpu.StaticMesh pebble = meshes.get("pebble"), light = meshes.get("pebble~1");
		for (int i = 0; i < pebbles.size(); i++) {
			Baked.Grass g = world.pebbles.get(i);
			if (s.camera.distance(g.x(), g.y(), g.z()) > 46 + g.radius() || !visible(g.x(), g.y(), g.z(), g.radius() + 4)) continue;
			pass.setVertexBuffer(1, pebbles.get(i).slice());
			(s.camera.distance(g.x(), g.y(), g.z()) > 10 + g.radius() ? light : pebble).draw(pass, g.count(), 0);
		}
		bind(pass, MOUNTAINS, STONE);
		meshes.get("far").draw(pass, 1, 0);
	}

	/** Drawn like the old world: by its own shader, and without a shadow. */
	private static boolean old(String mesh) {
		return mesh.equals("voxel") || mesh.startsWith("keep/");
	}

	private void instanced(RenderPass pass, String mesh, GpuBuffer buffer, int[] range) {
		pass.setVertexBuffer(1, buffer.slice(range[0] * 64L, range[1] * 64L));
		meshes.get(mesh).draw(pass, range[1], 0);
	}

	private void bind(RenderPass pass, RenderPipeline pipeline, String... samplers) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		pass.setUniform("Frame", frameBuffer.slice(0, FRAME_FLOATS * 4L));
		for (String t : samplers) {
			if (t.startsWith("Shadow")) pass.setUniform(t, (t.equals("ShadowNearTex") ? shadowNear : shadowFar).view, point);
			else pass.setUniform(t, textures.get(t), repeat);
		}
	}

	private void blit(RenderPipeline pipeline, Gpu.Target to, Gpu.Target from, boolean clear) {
		try (RenderPass pass = Gpu.encoder().createRenderPass(() -> "Bellbreaker blur", LIGHT, to.view, clear ? Optional.of(new Vector4f()) : Optional.empty())) {
			bind(pass, pipeline);
			pass.setUniform("SourceTex", from.view, clamp);
			if (pipeline == BRIGHT) pass.setUniform("DepthTex", depth.view, point);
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
		clean.set(viewProj);
		// Shift each frame by part of a pixel; the resolve pass knows by how much.
		int phase = frames++ % 16 + 1;
		float jx = (halton(phase, 2) - 0.5f) / colour.width, jy = (halton(phase, 3) - 0.5f) / colour.height;
		viewProj.set(new Matrix4f().translation(jx * 2, jy * 2, 0).mul(clean));
		viewProj.invert(inverse);
		boolean cut = fresh || lastMode != s.mode || s.camera.distance(lastCamera) > 12 || s.cut;
		if (cut) {
			before.set(clean);
			lastBody.set(s.body);
		}
		fresh = false;
		lastMode = s.mode;
		lastCamera.set(s.camera);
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
		before.get(f);
		before.set(clean);
		sunView(shadows[0], s.shadowFocus, 15, 60).get(f.position(48));
		sunView(shadows[1], s.farFocus, Math.max(1, s.shadowReach), 400).get(f.position(64));
		f.position(80);
		f.put(s.camera.x).put(s.camera.y).put(s.camera.z).put(s.time);
		f.put(Canyon.SUN.x).put(Canyon.SUN.y).put(Canyon.SUN.z).put(s.sun);
		f.put(Canyon.SUN_YAW).put(s.flash).put(s.ambient).put(s.fog);
		float grey = 0.75f * Math.max(s.gloom, s.dust);
		f.put(grey * (0.50f + 0.75f * s.dust)).put(grey * (0.60f + 0.35f * s.dust)).put(grey * (0.80f - 0.10f * s.dust)).put(1 - grey);
		f.put(s.gloom).put(s.wet).put(s.dust).put(0);
		f.put(s.hole.x).put(s.hole.y).put(s.hole.z).put(s.holeDistance);
		f.put(s.holeUp.x).put(s.holeUp.y).put(s.holeUp.z).put(s.holeGlow);
		f.put(colour.width).put(colour.height).put(Math.min(1, scale * 0.95f)).put(s.exposure);
		f.put(history[0].width).put(history[0].height).put(1f / history[0].width).put(1f / history[0].height);
		f.put(jx).put(jy).put(cut ? 1 : 0).put(zeroToOne ? 1 : 0);
		f.put(s.black).put(s.bars).put(s.saturation).put(s.white);
		f.put(s.slow).put(s.aberration).put(s.speed).put(s.hurt);
		// The painted sun sits on the horizon, lower than the light it casts.
		Vector3f sun = new Vector3f((float) Math.cos(Canyon.SUN_YAW), 0.035f, (float) Math.sin(Canyon.SUN_YAW)).mul(5000).add(s.camera);
		Vector4f p = viewProj.transform(new Vector4f(sun, 1));
		float facing = s.mode == Scene.Mode.WORLD ? Math.clamp((sun.sub(s.camera).normalize().dot(s.forward) - 0.15f) * 2.2f, 0f, 1f) : 0;
		f.put(p.x / Math.max(p.w, 1e-3f) * 0.5f + 0.5f).put(p.y / Math.max(p.w, 1e-3f) * 0.5f + 0.5f).put(facing).put(aspect);
		f.put(s.body.x).put(s.body.y).put(s.body.z).put(s.bodyShown ? 1 : 0);
		f.put(s.body.x - lastBody.x).put(s.body.y - lastBody.y).put(s.body.z - lastBody.z).put(0);
		lastBody.set(s.body);
		f.put(s.occluderCount).put(s.lightCount).put(s.shockCount).put(s.shadowReach > 0 ? 1 : 0);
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

	private static float halton(int i, int base) {
		float f = 1, r = 0;
		for (; i > 0; i /= base) r += (f /= base) * (i % base);
		return r;
	}

	/** World to shadow map, already in texture space. Snapped to whole texels so edges do not crawl. */
	private Matrix4f sunView(Matrix4f out, Vector3f focus, float reach, float depth) {
		light.setLookAlong(new Vector3f(Canyon.SUN).negate(), new Vector3f(0, 1, 0));
		Vector3f c = light.transformPosition(new Vector3f(focus));
		float texel = 2 * reach / SHADOW_SIZE;
		c.x = Math.round(c.x / texel) * texel;
		c.y = Math.round(c.y / texel) * texel;
		// Bigger is nearer the sun, as with the main depth buffer.
		return out.set(new Matrix4f().translation(0.5f, 0.5f, 0.5f).scale(0.5f / reach, 0.5f / reach, 0.5f / depth).translate(-c.x, -c.y, -c.z).mul(light));
	}

	private static void put(FloatBuffer f, float[] data, int used) {
		for (int i = 0; i < data.length; i++) f.put(i < used * 4 ? data[i] : 0);
	}
}
