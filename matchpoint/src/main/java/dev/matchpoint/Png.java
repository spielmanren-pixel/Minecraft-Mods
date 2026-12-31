package dev.matchpoint;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/** Makes a picture that every program can read out of plain colors. */
public final class Png {
	private Png() {
	}

	/** Colors with their strength first, one row after the other. */
	public static byte[] of(int[] colors, int wide, int high) {
		try {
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
		} catch (IOException e) {
			// Nothing here ever goes to a disk.
			throw new IllegalStateException(e);
		}
	}

	private static void part(DataOutputStream out, String name, byte[] data) throws IOException {
		byte[] letters = name.getBytes(StandardCharsets.US_ASCII);
		CRC32 sum = new CRC32();
		sum.update(letters);
		sum.update(data);
		out.writeInt(data.length);
		out.write(letters);
		out.write(data);
		out.writeInt((int) sum.getValue());
	}
}
