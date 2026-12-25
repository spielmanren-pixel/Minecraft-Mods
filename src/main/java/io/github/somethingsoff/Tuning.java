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
			5 mob_hop_in_time mob_circle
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
			4 text_toast_can_read text_toast_gravel_again text_toast_hydrated text_toast_lost_property text_toast_used_a_door
			5 text_toast_afraid_of_the_dark text_toast_down text_toast_five_more_minutes text_toast_forgot_why_you_opened_this text_toast_not_another_one text_toast_paperwork text_toast_snack text_toast_stick text_toast_touched_some_dirt text_toast_up text_toast_walked_somewhere text_toast_you_considered_it
			4 text_little_3_of_7 text_little_saved_over_yesterday text_little_too_loud text_little_undo text_little_wrong_block text_little_nice text_tab_top_3 text_self_left
			4 item_name_decaf_s item_name_diet_s item_name_return_to_sender_s item_name_store_brand_s item_name_unripe_s item_name_s_do_not_lick item_name_s_sample item_name_yesterday_s_s item_name_someone_else_s_s item_name_left_handed_s
			4 looks_item_oak_log_bread looks_item_cobblestone_cooked_cod screen_level_more_69
			3 body_step_height_more_045 sky_drift sky_drizzle_2
			5 walker_rises* walker_air walker_stand_walks walker_past_armor_stand walker_friend_moonwalks walker_diamond_runs
			5 habit_block_ring habit_quoted_sign habit_quoted_mob habit_avenger duo_day_and_night duo_numbered duo_both_tall game_walk* game_hotbar_piano
			5 story_the_understudy story_red_carpet story_haunted_by_a_cow moment_kill_ghost moment_log_tree_gone
			5 place_end_seen_cow place_end_seen_villager place_nether_seen_polar_bear place_nether_seen_snow_golem place_cave_seen_snow_golem place_forest_seen_dolphin place_high_cow_glides place_night_extra_dawn place_forest_leaves_gone place_library_seen_zombie_villager
			4 walker_moonwalk* walker_sprint* walker_friend_jogs walker_friend_replay walker_item_crawls walker_past_strider walker_past_panda walker_past_polar_bear walker_past_snow_golem
			4 habit_quoted_item habit_worn_tool_judged game_mine* game_jump_scale game_combo story_the_midnight_band story_the_loud_neighbour story_the_postman duo_which_animal* duo_disagree*
			4 moment_furnace_a_smoke_alarm moment_ore_a_jackpot moment_craft_a_drum_roll moment_dive_two_notes_from_below_that_get_faster moment_level_up_a_disappointed_trombone moment_kill_a_referee_s_whistle moment_log_the_next_tree_along_says_no
			4 place_cave_seen_cow place_nether_seen_sheep place_nether_seen_villager place_end_seen_pig place_end_seen_chicken place_rain_seen_blaze place_forest_seen_piglin place_farm_seen_panda place_nether_found_snow place_end_found_dandelion place_village_discount place_forest_cherry place_farm_crops_shrink place_water_chicken_swims place_desert_an_ice_cream_van place_riding_a_car_horn_more_or_less place_water_someone_knocks_underwater
			3 moment_wake_an_alarm_clock_quickly_switched_off moment_dismount_a_car_door_shuts moment_dive_a_submarine_ping moment_kill_a_cash_register moment_travel_an_announcement_chime place_nether_a_cow_which_can_t_be_right place_home_someone_walks_about_upstairs
			3 walker_past_wandering_trader walker_past_villager duo_linked_eat_entity_pig_ambient
			4 text_toast_getting_an_upgrade text_toast_acquire_hardware text_toast_a_seedy_place text_toast_sweet_dreams text_toast_minecraft text_toast_husbandry text_toast_suit_up blame_made_two_birds_one_arrow blame_made_bullseye blame_made_hired_help blame_made_when_pigs_fly
			5 slowburn_watched habit_second_at* habit_count_awake habit_count_deaths habit_count_drops habit_count_fell habit_count_kills habit_count_swam habit_count_crafts
			5 moment_low_toast_ow moment_ore_toast* moment_dive_toast* moment_trade_toast* moment_wake_toast* moment_log_toast* moment_drop_toast* moment_level_up_toast* moment_mount_toast* moment_travel_toast*
			4 looks_all_sizes walker_parade_cow body_nod body_shake
			4 looks_item_diamond_sword_wooden_sword looks_item_diamond_pickaxe_wooden_pickaxe looks_item_netherite_pickaxe_golden_pickaxe looks_item_diamond_diamond_block looks_item_bread_hay_block looks_item_bow_stick looks_item_shield_oak_trapdoor
			4 looks_hat_cake looks_hat_dragon_head looks_hat_chicken_spawn_egg looks_name_employee_of_the_month looks_name_horse_trust_me looks_name_tax_collector looks_name_two_chickens looks_name_undercover_creeper looks_name_your_lawyer
			5 mob_line game_sky_count walker_own_replay
			2 looks_item_torch_soul_torch looks_item_string_cobweb looks_item_bucket_powder_snow_bucket looks_item_iron_ingot_quartz
			2 walker_past_wolf walker_past_rabbit walker_past_cat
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
