package dev.matchpoint.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

/** Pictures that aren't in the file of the mod, because the mod draws them itself. To the game they're files like any other. */
public final class Made {
	private static final String SKIN = "textures/made/skin_";
	private static final Identifier ANY = Identifier.fromNamespaceAndPath("matchpoint", "icon.png");

	private Made() {
	}

	/** One of ours, or null for anything that's a file. */
	public static Resource resource(ResourceProvider from, Identifier id) {
		if (!id.getNamespace().equals("matchpoint") || !id.getPath().startsWith(SKIN)) return null;
		Resource file = from.getResource(ANY).orElse(null);
		if (file == null) return null;
		int which = Integer.parseInt(id.getPath().substring(SKIN.length(), id.getPath().length() - 4));
		return new Resource(file.source(), () -> new ByteArrayInputStream(png(SkinPaint.paint(which), SkinPaint.SIZE, SkinPaint.SIZE)));
	}

	/** Colors, with their strength first, as a picture that the game can read. */
	static byte[] png(int[] colors, int wide, int high) throws IOException {
		ByteArrayOutputStream rows = new ByteArrayOutputStream();
		try (DeflaterOutputStream packed = new DeflaterOutputStream(rows, new Deflater(Deflater.BEST_SPEED))) {
			byte[] row = new byte[wide * 4 + 1];
			for (int y = 0; y < high; y++) {
				for (int x = 0; x < wide; x++) {
					int c = colors[y * wide + x], at = x * 4 + 1;
					row[at] = (byte) (c >> 16);
					row[at + 1] = (byte) (c >> 8);
					row[at + 2] = (byte) c;
					row[at + 3] = (byte) (c >> 24);
				}
				packed.write(row);
			}
		}
		ByteArrayOutputStream all = new ByteArrayOutputStream(), head = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(all), start = new DataOutputStream(head);
		out.writeLong(0x89504E470D0A1A0AL);
		start.writeInt(wide);
		start.writeInt(high);
		start.write(new byte[] {8, 6, 0, 0, 0});
		part(out, "IHDR", head.toByteArray());
		part(out, "IDAT", rows.toByteArray());
		part(out, "IEND", new byte[0]);
		return all.toByteArray();
	}

	private static void part(DataOutputStream out, String name, byte[] data) throws IOException {
		byte[] letters = name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		CRC32 sum = new CRC32();
		sum.update(letters);
		sum.update(data);
		out.writeInt(data.length);
		out.write(letters);
		out.write(data);
		out.writeInt((int) sum.getValue());
	}
}
