package io.github.somethingsoff;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Second thoughts about how obvious things are. The aim is the chance that someone who has played a couple of
 * months notices: level 1 10%, 2 20%, 3 30%, 4 50%, 5 everybody. A line here beats the level a prank was written with.
 * To move something, add its name (/find shows them) to a line. A * at the end stands for anything.
 */
final class Tuning {
	private static final String LEVELS = """
			5 sky_guardian sky_strobe sky_night_ten
			5 body_gravity_less_055 body_bounciness_more_06 body_friction_modifier_less_085 body_look_all_the_way_round body_look_at_the_sky body_sway body_movement_speed_less_035 body_hotbar_roll
			5 gerald_bar gerald_ring gerald_toast gerald_joined gerald_cluck_chat gerald_blamed
			5 mob_hop_in_time mob_circle looks_all_sizes
			5 text_bar_bedtime text_bar_behind_you text_bar_gravel text_bar_someone text_bar_you text_bar_chicken text_bar_cow text_bar_patience text_bar_sleep
			5 text_toast_being_watched_1_5 text_toast_he_knows text_toast_it_wasn_t_like_that_yesterday text_toast_that_wasn_t_the_wind text_toast_the_cows_agree text_toast_turn_around text_toast_two_of_you text_toast_you_blinked text_toast_you_ve_been_here_before text_toast_you_weren_t_supposed_to_see_this
			5 text_game_says_demo* text_game_says_multiplayer_disconnect_idling text_self_died
			5 text_little_again text_little_don_t text_little_he_s_still_there text_little_not_that_one text_little_shh text_little_they_heard_that text_little_you_re_getting_warmer
			5 blame_both_told blame_made_knows_what_they_did blame_made_moved_your_chest blame_made_said_nothing blame_made_stood_behind_you
			5 item_name_put_the_s_down item_name_s_but_it_knows item_name_s_don_t_look_up item_name_s_has_seen_things item_name_s_misses_you item_name_s_whispers_your_name item_name_emotional_support_s item_name_this_is_not_a_s
			5 menu_title_4* screen_level_more_1000
			4 menu_title_3_fridge menu_title_3_lost_property menu_title_3_smaller_than_it_looks menu_title_3_someone_s_chest menu_title_3_chest_read_only
			4 body_gravity_less_03 body_bounciness_more_03 body_jump_strength_more_022 body_friction_modifier_less_05 body_step_height_more_09
			4 sky_night_second gerald_pair mob_all_hop mob_all_follow slowburn_wrong_hour
			4 text_toast_afraid_of_the_dark text_toast_can_read text_toast_down text_toast_five_more_minutes text_toast_forgot_why_you_opened_this text_toast_gravel_again text_toast_hydrated text_toast_lost_property text_toast_not_another_one text_toast_paperwork text_toast_snack text_toast_stick text_toast_touched_some_dirt text_toast_up text_toast_used_a_door text_toast_walked_somewhere text_toast_you_considered_it
			4 text_little_3_of_7 text_little_saved_over_yesterday text_little_too_loud text_little_undo text_little_wrong_block text_little_nice text_tab_top_3 text_self_left
			4 item_name_decaf_s item_name_diet_s item_name_return_to_sender_s item_name_store_brand_s item_name_unripe_s item_name_s_do_not_lick item_name_s_sample item_name_yesterday_s_s item_name_someone_else_s_s item_name_left_handed_s
			4 looks_item_oak_log_bread looks_item_cobblestone_cooked_cod screen_level_more_69
			3 body_step_height_more_045 sky_drift sky_drizzle_2
			""";

	private static final Map<String, Integer> EXACT = new LinkedHashMap<>();
	private static final Map<String, Integer> STARTS = new LinkedHashMap<>();
	private static final Set<String> USED = new HashSet<>();

	static {
		for (String line : LEVELS.strip().split("\n")) {
			String[] words = line.strip().split(" ");
			for (int i = 1; i < words.length; i++) {
				boolean start = words[i].endsWith("*");
				(start ? STARTS : EXACT).put(start ? words[i].substring(0, words[i].length() - 1) : words[i], Integer.parseInt(words[0]));
			}
		}
	}

	private Tuning() {
	}

	static int level(String id, int written) {
		if (EXACT.containsKey(id)) {
			USED.add(id);
			return EXACT.get(id);
		}
		for (var e : STARTS.entrySet()) {
			if (id.startsWith(e.getKey())) {
				USED.add(e.getKey());
				return e.getValue();
			}
		}
		return written;
	}

	/** Names in the table that don't match any prank. */
	static Set<String> unused() {
		Set<String> all = new HashSet<>(EXACT.keySet());
		all.addAll(STARTS.keySet());
		all.removeAll(USED);
		return all;
	}
}
