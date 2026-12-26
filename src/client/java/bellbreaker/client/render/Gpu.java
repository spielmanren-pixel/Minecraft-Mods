package bellbreaker.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import bellbreaker.client.world.Mesh;

/** Small wrappers over the game's graphics device. */
final class Gpu {
	private Gpu() {}

	static final VertexFormat MESH = VertexFormat.builder(0)
		.addAttribute("Position", GpuFormat.RGB32_FLOAT).addAttribute("Normal", GpuFormat.RGBA8_SNORM).addAttribute("Baked", GpuFormat.RGBA8_UNORM).build();
	/** Three rows of a transform and four parameters, one per instance. */
	static final VertexFormat INSTANCE = VertexFormat.builder(1)
		.addAttribute("Row0", GpuFormat.RGBA32_FLOAT).addAttribute("Row1", GpuFormat.RGBA32_FLOAT)
		.addAttribute("Row2", GpuFormat.RGBA32_FLOAT).addAttribute("Params", GpuFormat.RGBA32_FLOAT).build();
	static final VertexFormat TUFT = VertexFormat.builder(1)
		.addAttribute("Tuft", GpuFormat.RGBA32_FLOAT).addAttribute("TuftB", GpuFormat.RGBA32_FLOAT).build();
	static final VertexFormat PARTICLE = VertexFormat.builder(1)
		.addAttribute("PosSize", GpuFormat.RGBA32_FLOAT).addAttribute("Streak", GpuFormat.RGBA32_FLOAT).addAttribute("Colour", GpuFormat.RGBA32_FLOAT).build();

	static GpuDevice device() {
		return RenderSystem.getDevice();
	}

	static CommandEncoder encoder() {
		return device().createCommandEncoder();
	}

	static final class StaticMesh implements AutoCloseable {
		final GpuBuffer vertices, indices;
		final int count;
		final float edge, reach;

		StaticMesh(String name, Mesh m) {
			vertices = device().createBuffer(() -> "Bellbreaker " + name, GpuBuffer.USAGE_VERTEX, m.vertexBytes());
			indices = device().createBuffer(() -> "Bellbreaker " + name + " indices", GpuBuffer.USAGE_INDEX, m.indexBytes());
			count = m.indices;
			edge = m.edge();
			reach = m.reach();
		}

		void draw(RenderPass pass, int instances, int firstInstance) {
			pass.setVertexBuffer(0, vertices.slice());
			pass.setIndexBuffer(indices, IndexType.INT);
			pass.drawIndexed(count, instances, 0, 0, firstInstance);
		}

		@Override
		public void close() {
			vertices.close();
			indices.close();
		}
	}

	/** Refilled every frame. Three copies so the GPU never waits for the CPU. */
	static final class Stream implements AutoCloseable {
		private final String name;
		private final int usage;
		private final GpuBuffer[] ring = new GpuBuffer[3];
		private int turn;
		private ByteBuffer staging;
		FloatBuffer data;

		Stream(String name, int usage, int floats) {
			this.name = name;
			this.usage = usage | GpuBuffer.USAGE_COPY_DST;
			staging = MemoryUtil.memAlloc(floats * 4);
			data = staging.asFloatBuffer();
		}

		void reserve(int floats) {
			if (data.remaining() >= floats) return;
			int at = data.position();
			staging = MemoryUtil.memRealloc(staging, Math.max(staging.capacity() * 2, (at + floats) * 4));
			staging.order(ByteOrder.nativeOrder());
			data = staging.asFloatBuffer();
			data.position(at);
		}

		void begin() {
			data.clear();
		}

		GpuBuffer upload() {
			turn = (turn + 1) % ring.length;
			if (ring[turn] == null || ring[turn].size() < staging.capacity()) {
				if (ring[turn] != null) ring[turn].close();
				ring[turn] = device().createBuffer(() -> "Bellbreaker " + name, usage, staging.capacity());
			}
			int bytes = data.position() * 4;
			if (bytes > 0) encoder().writeToBuffer(ring[turn].slice(0, bytes), staging.slice(0, bytes).order(ByteOrder.nativeOrder()));
			return ring[turn];
		}

		@Override
		public void close() {
			for (GpuBuffer b : ring) if (b != null) b.close();
			MemoryUtil.memFree(staging);
		}
	}

	static final class Target implements AutoCloseable {
		final GpuTexture texture;
		final GpuTextureView view;
		final int width, height;

		Target(String name, GpuFormat format, int width, int height) {
			this.width = Math.max(1, width);
			this.height = Math.max(1, height);
			texture = device().createTexture("Bellbreaker " + name, GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, format, this.width, this.height, 1, 1);
			view = device().createTextureView(texture);
		}

		@Override
		public void close() {
			view.close();
			texture.close();
		}
	}

	/** Decoded pixels with a full mip chain, prepared off the render thread. */
	static final class Pixels {
		final int width, height;
		final ByteBuffer[] levels;

		private Pixels(int width, int height, ByteBuffer base) {
			this.width = width;
			this.height = height;
			int count = 1 + (int) Math.floor(Math.log(Math.min(width, height)) / Math.log(2));
			levels = new ByteBuffer[count];
			levels[0] = base;
			int w = width, h = height;
			for (int l = 1; l < count; l++) {
				ByteBuffer src = levels[l - 1];
				int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
				ByteBuffer dst = MemoryUtil.memAlloc(nw * nh * 4);
				for (int y = 0; y < nh; y++)
					for (int x = 0; x < nw; x++) {
						int a = (y * 2 * w + x * 2) * 4, b = a + 4 * Math.min(1, w - 1), c = a + 4 * w * Math.min(1, h - 1), d = c + b - a;
						for (int ch = 0; ch < 4; ch++) {
							int sum = (src.get(a + ch) & 255) + (src.get(b + ch) & 255) + (src.get(c + ch) & 255) + (src.get(d + ch) & 255);
							dst.put((y * nw + x) * 4 + ch, (byte) ((sum + 2) / 4));
						}
					}
				levels[l] = dst;
				w = nw;
				h = nh;
			}
		}

		static Pixels of(int width, int height, byte[] rgba) {
			return new Pixels(width, height, MemoryUtil.memAlloc(rgba.length).put(rgba).flip());
		}

		static Pixels load(String name) {
			String path = "/assets/bellbreaker/textures/" + name;
			ByteBuffer file = null;
			try (InputStream in = Gpu.class.getResourceAsStream(path); MemoryStack stack = MemoryStack.stackPush()) {
				if (in == null) throw new IOException("Missing " + path);
				byte[] bytes = in.readAllBytes();
				file = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
				var w = stack.mallocInt(1);
				var h = stack.mallocInt(1);
				ByteBuffer pixels = STBImage.stbi_load_from_memory(file, w, h, stack.mallocInt(1), 4);
				if (pixels == null) throw new IOException(path + ": " + STBImage.stbi_failure_reason());
				ByteBuffer copy = MemoryUtil.memAlloc(pixels.remaining());
				MemoryUtil.memCopy(pixels, copy);
				STBImage.stbi_image_free(pixels);
				return new Pixels(w.get(0), h.get(0), copy);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			} finally {
				if (file != null) MemoryUtil.memFree(file);
			}
		}

		GpuTextureView upload(String name) {
			GpuTexture t = device().createTexture("Bellbreaker " + name, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, width, height, 1, levels.length);
			int w = width, h = height;
			for (int l = 0; l < levels.length; l++) {
				encoder().writeToTexture(t, levels[l], l, 0, 0, 0, w, h);
				MemoryUtil.memFree(levels[l]);
				w = Math.max(1, w / 2);
				h = Math.max(1, h / 2);
			}
			return device().createTextureView(t);
		}
	}
}
