package bellbreaker.client.home;

import bellbreaker.home.Beast;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** The creatures in cuboids, built from what tools/make_mobs.py wrote, and posed from what they are doing. */
final class BeastModel extends EntityModel<BeastRenderer.State> {
	private static final String[] SIDES = {"right", "left"};
	private final String name;
	private final Map<String, ModelPart> parts = new HashMap<>();
	private final int legs;

	BeastModel(String name, ModelPart root) {
		super(root);
		this.name = name;
		for (String n : names(name)) parts.put(n, null);
		find(root);
		int n = 0;
		while (parts.containsKey("leg" + n)) n++;
		legs = n;
	}

	private void find(ModelPart at) {
		for (String n : parts.keySet()) if (at.hasChild(n)) {
			parts.put(n, at.getChild(n));
			find(at.getChild(n));
		}
	}

	private static JsonObject read(String name) {
		try (var in = new InputStreamReader(BeastModel.class.getResourceAsStream("/assets/bellbreaker/mobs/" + name + ".json"), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(in).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static java.util.List<String> names(String name) {
		java.util.List<String> out = new java.util.ArrayList<>();
		for (JsonElement e : read(name).getAsJsonArray("parts")) out.add(e.getAsJsonObject().get("name").getAsString());
		return out;
	}

	private static float f(JsonArray a, int i) {
		return a.get(i).getAsFloat();
	}

	/** The file has y going up from the ground and x to the other side. The game's models have both the other way round. */
	static LayerDefinition layer(String name) {
		JsonObject json = read(name);
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> made = new HashMap<>();
		for (JsonElement e : json.getAsJsonArray("parts")) {
			JsonObject p = e.getAsJsonObject();
			JsonArray at = p.getAsJsonArray("at"), rot = p.getAsJsonArray("rot");
			CubeListBuilder cubes = CubeListBuilder.create();
			for (JsonElement b : p.getAsJsonArray("boxes")) {
				JsonArray q = b.getAsJsonArray();
				cubes.texOffs(q.get(0).getAsInt(), q.get(1).getAsInt()).addBox(-f(q, 2) - f(q, 5), -f(q, 3) - f(q, 6), f(q, 4), f(q, 5), f(q, 6), f(q, 7));
			}
			boolean top = p.get("parent").isJsonNull();
			PartDefinition parent = top ? mesh.getRoot() : made.get(p.get("parent").getAsString());
			String n = p.get("name").getAsString();
			made.put(n, parent.addOrReplaceChild(n, cubes, PartPose.offsetAndRotation(-f(at, 0), (top ? 24 : 0) - f(at, 1), f(at, 2), -f(rot, 0), f(rot, 1) * -1, f(rot, 2))));
		}
		int size = json.get("size").getAsInt();
		return LayerDefinition.create(mesh, size, size);
	}

	private ModelPart part(String n) {
		return parts.get(n);
	}

	@Override
	public void setupAnim(BeastRenderer.State s) {
		super.setupAnim(s);
		float t = s.ageInTicks, since = s.since, walk = s.walkAnimationPos, stride = Math.min(1, s.walkAnimationSpeed);
		ModelPart body = part("body"), head = part("head");
		if (head != null && !name.equals("kite")) {
			head.yRot += Math.clamp(s.yRot, -40f, 40f) * Mth.DEG_TO_RAD;
			head.xRot += Math.clamp(s.xRot, -30f, 30f) * Mth.DEG_TO_RAD;
		}
		boolean big = name.equals("bellwether");
		float pace = big ? 0.35f : name.equals("lobber") ? 0.7f : 1.1f, swing = big ? 0.22f : 0.5f;
		for (int i = 0; i < legs; i++) { // the legs that move together are never neighbours
			float phase = walk * pace + ((i / 2 + i % 2) % 2 == 0 ? 0 : Mth.PI), out = i % 2 == 0 ? 1 : -1;
			ModelPart leg = part("leg" + i), shin = part("shin" + i);
			leg.yRot += Mth.cos(phase) * swing * stride;
			float lift = Math.max(0, Mth.sin(phase)) * stride * (big ? 0.18f : 0.45f);
			if (legs != 3 || i < 2) {
				leg.zRot += out * lift;
				shin.zRot -= out * lift * 0.6f;
			} else leg.xRot += lift;
			leg.zRot += out * 0.02f * Mth.sin(t * 0.09f + i);
		}
		if (body != null) body.y += Mth.sin(t * 0.09f) * (big ? 1.4f : 0.35f);
		float wind = s.act == Beast.WINDUP ? Math.min(1, since / 12) : 0, go = s.act == Beast.ATTACK ? 1 : 0, tired = s.act == Beast.TIRED ? Math.min(1, since / 8) : 0;
		switch (name) {
			case "crawler" -> part("tail").xRot += 0.12f * Mth.sin(t * 0.2f) + 0.3f * s.bite;
			case "burster" -> {
				ModelPart sac = part("sac");
				float swell = 1 + 0.03f * Mth.sin(t * 0.25f) + (s.act == Beast.WINDUP ? 0.45f * Math.min(1, since / 24) + 0.05f * Mth.sin(since * 1.9f) : 0);
				sac.xScale = sac.yScale = sac.zScale = swell;
			}
			case "lobber" -> {
				part("spout").xRot += -0.5f * wind + 0.9f * go * Math.max(0, 1 - since / 10);
				body.y += 3 * wind;
			}
			case "shellback", "bull" -> {
				body.xRot += 0.22f * wind + 0.28f * go - 0.3f * tired;
				part("shell").xRot += -0.75f * tired; // the shell gapes and the soft part shows
				head.xRot += 0.35f * tired;
				body.y += 2.5f * tired;
			}
			case "kite" -> {
				float flap = s.act == Beast.ATTACK ? -0.55f : s.act == Beast.TIRED ? 0.35f + 0.25f * Mth.sin(t * 0.9f) : 0.45f * Mth.sin(t * 0.5f);
				for (int i = 0; i < 2; i++) {
					float k = i == 0 ? 1 : -1;
					part("wing_" + SIDES[i]).zRot += k * flap;
					part("tip_" + SIDES[i]).zRot += k * (s.act == Beast.ATTACK ? -0.3f : 0.6f * Mth.sin(t * 0.5f - 0.9f));
					part("hind_" + SIDES[i]).zRot += k * flap * 0.7f;
				}
				part("tail").xRot += 0.12f * Mth.sin(t * 0.3f);
				body.xRot += s.xRot * Mth.DEG_TO_RAD * 0.8f;
			}
			case "delver" -> {
				float down = s.act == Beast.BURIED ? Math.min(1, since / 8) : s.act == Beast.WINDUP ? 1 - 0.2f * wind : 0, up = go * Math.max(0, 1 - since / 8);
				body.y += 30 * down - 9 * up;
				for (int i = 0; i < 2; i++) {
					float k = i == 0 ? 1 : -1;
					part("arm_" + SIDES[i]).zRot += k * (0.1f * Mth.sin(t * 0.15f) + 1.7f * up + 0.7f * s.bite);
					part("arm_" + SIDES[i]).xRot -= 0.9f * s.bite;
				}
				part("mid").zRot += 0.05f * Mth.sin(t * 0.12f);
				part("mid").xRot += 0.3f * tired;
			}
			case "bellwether" -> {
				body.y += 34 * tired;
				body.xRot += 0.1f * tired - 0.1f * wind;
				for (int i = 0; i < legs; i++) {
					float out = i % 2 == 0 ? 1 : -1;
					part("leg" + i).y += 34 * tired;
					part("leg" + i).zRot += out * 0.5f * tired;
					part("shin" + i).zRot -= out * 0.85f * tired;
				}
				// The front leg nearer to the mark comes up, and down.
				float raise = s.act == Beast.WINDUP ? Mth.sin(Math.min(1, since / 20) * Mth.HALF_PI) : go * Math.max(0, 1 - since / 3);
				part("leg0").zRot += 0.7f * raise;
				part("leg0").yRot += 0.5f * raise;
				part("shin0").zRot -= 0.5f * raise;
				part("bell").xRot += 0.18f * Mth.sin(t * 0.07f);
			}
			default -> {}
		}
	}
}
