package eg.seero.core.designsystem.icon

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import eg.seero.core.designsystem.generated.resources.Res
import eg.seero.core.designsystem.generated.resources.ic_add
import eg.seero.core.designsystem.generated.resources.ic_add_a_photo
import eg.seero.core.designsystem.generated.resources.ic_add_a_photo_filled
import eg.seero.core.designsystem.generated.resources.ic_apps
import eg.seero.core.designsystem.generated.resources.ic_arrow_back
import eg.seero.core.designsystem.generated.resources.ic_arrow_forward
import eg.seero.core.designsystem.generated.resources.ic_backpack
import eg.seero.core.designsystem.generated.resources.ic_backpack_filled
import eg.seero.core.designsystem.generated.resources.ic_badge
import eg.seero.core.designsystem.generated.resources.ic_badge_filled
import eg.seero.core.designsystem.generated.resources.ic_beach_access
import eg.seero.core.designsystem.generated.resources.ic_beach_access_filled
import eg.seero.core.designsystem.generated.resources.ic_bedtime
import eg.seero.core.designsystem.generated.resources.ic_bedtime_filled
import eg.seero.core.designsystem.generated.resources.ic_block
import eg.seero.core.designsystem.generated.resources.ic_bolt
import eg.seero.core.designsystem.generated.resources.ic_bolt_filled
import eg.seero.core.designsystem.generated.resources.ic_calendar_month
import eg.seero.core.designsystem.generated.resources.ic_calendar_month_filled
import eg.seero.core.designsystem.generated.resources.ic_campaign
import eg.seero.core.designsystem.generated.resources.ic_campaign_filled
import eg.seero.core.designsystem.generated.resources.ic_chat
import eg.seero.core.designsystem.generated.resources.ic_chat_filled
import eg.seero.core.designsystem.generated.resources.ic_check
import eg.seero.core.designsystem.generated.resources.ic_check_circle
import eg.seero.core.designsystem.generated.resources.ic_check_circle_filled
import eg.seero.core.designsystem.generated.resources.ic_chevron_right
import eg.seero.core.designsystem.generated.resources.ic_circle
import eg.seero.core.designsystem.generated.resources.ic_circle_filled
import eg.seero.core.designsystem.generated.resources.ic_close
import eg.seero.core.designsystem.generated.resources.ic_cloud_off
import eg.seero.core.designsystem.generated.resources.ic_cloud_off_filled
import eg.seero.core.designsystem.generated.resources.ic_confirmation_number
import eg.seero.core.designsystem.generated.resources.ic_confirmation_number_filled
import eg.seero.core.designsystem.generated.resources.ic_content_copy
import eg.seero.core.designsystem.generated.resources.ic_content_copy_filled
import eg.seero.core.designsystem.generated.resources.ic_credit_card
import eg.seero.core.designsystem.generated.resources.ic_credit_card_filled
import eg.seero.core.designsystem.generated.resources.ic_delete
import eg.seero.core.designsystem.generated.resources.ic_delete_filled
import eg.seero.core.designsystem.generated.resources.ic_directions_bus
import eg.seero.core.designsystem.generated.resources.ic_directions_bus_filled
import eg.seero.core.designsystem.generated.resources.ic_do_not_disturb_on
import eg.seero.core.designsystem.generated.resources.ic_do_not_disturb_on_filled
import eg.seero.core.designsystem.generated.resources.ic_done_all
import eg.seero.core.designsystem.generated.resources.ic_error
import eg.seero.core.designsystem.generated.resources.ic_error_filled
import eg.seero.core.designsystem.generated.resources.ic_event
import eg.seero.core.designsystem.generated.resources.ic_event_busy
import eg.seero.core.designsystem.generated.resources.ic_event_busy_filled
import eg.seero.core.designsystem.generated.resources.ic_event_filled
import eg.seero.core.designsystem.generated.resources.ic_event_seat
import eg.seero.core.designsystem.generated.resources.ic_event_seat_filled
import eg.seero.core.designsystem.generated.resources.ic_event_upcoming
import eg.seero.core.designsystem.generated.resources.ic_event_upcoming_filled
import eg.seero.core.designsystem.generated.resources.ic_favorite
import eg.seero.core.designsystem.generated.resources.ic_favorite_filled
import eg.seero.core.designsystem.generated.resources.ic_flashlight_off
import eg.seero.core.designsystem.generated.resources.ic_flashlight_off_filled
import eg.seero.core.designsystem.generated.resources.ic_flashlight_on
import eg.seero.core.designsystem.generated.resources.ic_flashlight_on_filled
import eg.seero.core.designsystem.generated.resources.ic_flutter_dash
import eg.seero.core.designsystem.generated.resources.ic_format_list_bulleted
import eg.seero.core.designsystem.generated.resources.ic_groups
import eg.seero.core.designsystem.generated.resources.ic_groups_filled
import eg.seero.core.designsystem.generated.resources.ic_history
import eg.seero.core.designsystem.generated.resources.ic_home
import eg.seero.core.designsystem.generated.resources.ic_home_filled
import eg.seero.core.designsystem.generated.resources.ic_hourglass_top
import eg.seero.core.designsystem.generated.resources.ic_how_to_reg
import eg.seero.core.designsystem.generated.resources.ic_how_to_reg_filled
import eg.seero.core.designsystem.generated.resources.ic_info
import eg.seero.core.designsystem.generated.resources.ic_info_filled
import eg.seero.core.designsystem.generated.resources.ic_ios_share
import eg.seero.core.designsystem.generated.resources.ic_keyboard
import eg.seero.core.designsystem.generated.resources.ic_keyboard_filled
import eg.seero.core.designsystem.generated.resources.ic_local_cafe
import eg.seero.core.designsystem.generated.resources.ic_local_cafe_filled
import eg.seero.core.designsystem.generated.resources.ic_location_on
import eg.seero.core.designsystem.generated.resources.ic_location_on_filled
import eg.seero.core.designsystem.generated.resources.ic_lock
import eg.seero.core.designsystem.generated.resources.ic_lock_filled
import eg.seero.core.designsystem.generated.resources.ic_lock_person
import eg.seero.core.designsystem.generated.resources.ic_lock_person_filled
import eg.seero.core.designsystem.generated.resources.ic_logout
import eg.seero.core.designsystem.generated.resources.ic_map
import eg.seero.core.designsystem.generated.resources.ic_map_filled
import eg.seero.core.designsystem.generated.resources.ic_mark_email_read
import eg.seero.core.designsystem.generated.resources.ic_mark_email_read_filled
import eg.seero.core.designsystem.generated.resources.ic_mark_email_unread
import eg.seero.core.designsystem.generated.resources.ic_mark_email_unread_filled
import eg.seero.core.designsystem.generated.resources.ic_more_vert
import eg.seero.core.designsystem.generated.resources.ic_no_photography
import eg.seero.core.designsystem.generated.resources.ic_no_photography_filled
import eg.seero.core.designsystem.generated.resources.ic_notifications
import eg.seero.core.designsystem.generated.resources.ic_notifications_active
import eg.seero.core.designsystem.generated.resources.ic_notifications_active_filled
import eg.seero.core.designsystem.generated.resources.ic_notifications_filled
import eg.seero.core.designsystem.generated.resources.ic_palette
import eg.seero.core.designsystem.generated.resources.ic_palette_filled
import eg.seero.core.designsystem.generated.resources.ic_pause
import eg.seero.core.designsystem.generated.resources.ic_pause_filled
import eg.seero.core.designsystem.generated.resources.ic_payments
import eg.seero.core.designsystem.generated.resources.ic_payments_filled
import eg.seero.core.designsystem.generated.resources.ic_person
import eg.seero.core.designsystem.generated.resources.ic_person_filled
import eg.seero.core.designsystem.generated.resources.ic_person_remove
import eg.seero.core.designsystem.generated.resources.ic_person_remove_filled
import eg.seero.core.designsystem.generated.resources.ic_pin_drop
import eg.seero.core.designsystem.generated.resources.ic_pin_drop_filled
import eg.seero.core.designsystem.generated.resources.ic_play_arrow
import eg.seero.core.designsystem.generated.resources.ic_play_arrow_filled
import eg.seero.core.designsystem.generated.resources.ic_qr_code_scanner
import eg.seero.core.designsystem.generated.resources.ic_rate_review
import eg.seero.core.designsystem.generated.resources.ic_rate_review_filled
import eg.seero.core.designsystem.generated.resources.ic_remove
import eg.seero.core.designsystem.generated.resources.ic_restaurant
import eg.seero.core.designsystem.generated.resources.ic_sailing
import eg.seero.core.designsystem.generated.resources.ic_sailing_filled
import eg.seero.core.designsystem.generated.resources.ic_schedule
import eg.seero.core.designsystem.generated.resources.ic_schedule_filled
import eg.seero.core.designsystem.generated.resources.ic_search
import eg.seero.core.designsystem.generated.resources.ic_sell
import eg.seero.core.designsystem.generated.resources.ic_sell_filled
import eg.seero.core.designsystem.generated.resources.ic_settings
import eg.seero.core.designsystem.generated.resources.ic_settings_filled
import eg.seero.core.designsystem.generated.resources.ic_smartphone
import eg.seero.core.designsystem.generated.resources.ic_smartphone_filled
import eg.seero.core.designsystem.generated.resources.ic_sort
import eg.seero.core.designsystem.generated.resources.ic_star
import eg.seero.core.designsystem.generated.resources.ic_star_filled
import eg.seero.core.designsystem.generated.resources.ic_sticky_note_2
import eg.seero.core.designsystem.generated.resources.ic_sticky_note_2_filled
import eg.seero.core.designsystem.generated.resources.ic_storefront
import eg.seero.core.designsystem.generated.resources.ic_storefront_filled
import eg.seero.core.designsystem.generated.resources.ic_sunny
import eg.seero.core.designsystem.generated.resources.ic_sunny_filled
import eg.seero.core.designsystem.generated.resources.ic_support_agent
import eg.seero.core.designsystem.generated.resources.ic_tab_home
import eg.seero.core.designsystem.generated.resources.ic_tab_home_filled
import eg.seero.core.designsystem.generated.resources.ic_tab_hosts
import eg.seero.core.designsystem.generated.resources.ic_tab_hosts_filled
import eg.seero.core.designsystem.generated.resources.ic_tab_map
import eg.seero.core.designsystem.generated.resources.ic_tab_map_filled
import eg.seero.core.designsystem.generated.resources.ic_tab_my_trips
import eg.seero.core.designsystem.generated.resources.ic_tab_my_trips_filled
import eg.seero.core.designsystem.generated.resources.ic_tab_profile
import eg.seero.core.designsystem.generated.resources.ic_tab_profile_filled
import eg.seero.core.designsystem.generated.resources.ic_timer
import eg.seero.core.designsystem.generated.resources.ic_timer_filled
import eg.seero.core.designsystem.generated.resources.ic_translate
import eg.seero.core.designsystem.generated.resources.ic_travel_explore
import eg.seero.core.designsystem.generated.resources.ic_undo
import eg.seero.core.designsystem.generated.resources.ic_verified
import eg.seero.core.designsystem.generated.resources.ic_verified_filled
import eg.seero.core.designsystem.generated.resources.ic_visibility
import eg.seero.core.designsystem.generated.resources.ic_visibility_filled
import eg.seero.core.designsystem.generated.resources.ic_visibility_off
import eg.seero.core.designsystem.generated.resources.ic_visibility_off_filled
import eg.seero.core.designsystem.generated.resources.ic_waves
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.vectorResource

/**
 * Every icon the design uses: Material Symbols Rounded, 24px, weight 400, grade 0, the axes the
 * prototype sets on its icon font. Features use these entries and never `Res.drawable.*`. The
 * resource class is internal to this module, so the compiler enforces that.
 *
 * Each entry has an [outlined] (FILL 0) and a [filled] (FILL 1) form. The prototype draws an icon
 * filled where its markup says `class="ms f"`. Where the two forms are identical upstream (arrows,
 * add, close, …), both return the same drawable.
 *
 * **Direction.** Mirroring is built into the drawables (`android:autoMirrored`, which
 * `vectorResource` honours), exactly where Google marks the symbol as directional: [ArrowBack],
 * [ArrowForward], [Chat], [EventUpcoming], [FormatListBulleted]. In RTL they flip on their own.
 * Always use [ArrowBack] for "back" and [ArrowForward] for a forward CTA, and never pick an icon by
 * locale. The prototype swaps `arrow_back`/`arrow_forward` by language only because its icon font
 * cannot mirror; doing that here as well would flip the arrow twice.
 *
 * To add one: put the Symbols name in `scripts/import-material-symbols.sh`, run it, add the entry.
 */
enum class SeeroIcons(
    private val outlinedRes: DrawableResource,
    private val filledRes: DrawableResource,
) {
    Add(Res.drawable.ic_add, Res.drawable.ic_add),
    Apps(Res.drawable.ic_apps, Res.drawable.ic_apps),
    ArrowBack(Res.drawable.ic_arrow_back, Res.drawable.ic_arrow_back),
    ArrowForward(Res.drawable.ic_arrow_forward, Res.drawable.ic_arrow_forward),
    Backpack(Res.drawable.ic_backpack, Res.drawable.ic_backpack_filled),
    BeachAccess(Res.drawable.ic_beach_access, Res.drawable.ic_beach_access_filled),
    Bedtime(Res.drawable.ic_bedtime, Res.drawable.ic_bedtime_filled),
    Block(Res.drawable.ic_block, Res.drawable.ic_block),
    CalendarMonth(Res.drawable.ic_calendar_month, Res.drawable.ic_calendar_month_filled),
    Campaign(Res.drawable.ic_campaign, Res.drawable.ic_campaign_filled),
    Chat(Res.drawable.ic_chat, Res.drawable.ic_chat_filled),
    Check(Res.drawable.ic_check, Res.drawable.ic_check),
    Circle(Res.drawable.ic_circle, Res.drawable.ic_circle_filled),
    Close(Res.drawable.ic_close, Res.drawable.ic_close),
    CreditCard(Res.drawable.ic_credit_card, Res.drawable.ic_credit_card_filled),
    DirectionsBus(Res.drawable.ic_directions_bus, Res.drawable.ic_directions_bus_filled),
    Event(Res.drawable.ic_event, Res.drawable.ic_event_filled),
    EventBusy(Res.drawable.ic_event_busy, Res.drawable.ic_event_busy_filled),
    EventSeat(Res.drawable.ic_event_seat, Res.drawable.ic_event_seat_filled),
    EventUpcoming(Res.drawable.ic_event_upcoming, Res.drawable.ic_event_upcoming_filled),
    Favorite(Res.drawable.ic_favorite, Res.drawable.ic_favorite_filled),
    FlutterDash(Res.drawable.ic_flutter_dash, Res.drawable.ic_flutter_dash),
    FormatListBulleted(Res.drawable.ic_format_list_bulleted, Res.drawable.ic_format_list_bulleted),
    Groups(Res.drawable.ic_groups, Res.drawable.ic_groups_filled),
    History(Res.drawable.ic_history, Res.drawable.ic_history),
    Home(Res.drawable.ic_home, Res.drawable.ic_home_filled),
    Info(Res.drawable.ic_info, Res.drawable.ic_info_filled),
    IosShare(Res.drawable.ic_ios_share, Res.drawable.ic_ios_share),
    LocalCafe(Res.drawable.ic_local_cafe, Res.drawable.ic_local_cafe_filled),

    /** The prototype's `place`: a ligature alias in the icon font for the `location_on` symbol. */
    Place(Res.drawable.ic_location_on, Res.drawable.ic_location_on_filled),
    Lock(Res.drawable.ic_lock, Res.drawable.ic_lock_filled),
    Map(Res.drawable.ic_map, Res.drawable.ic_map_filled),
    MoreVert(Res.drawable.ic_more_vert, Res.drawable.ic_more_vert),
    NotificationsActive(Res.drawable.ic_notifications_active, Res.drawable.ic_notifications_active_filled),
    Palette(Res.drawable.ic_palette, Res.drawable.ic_palette_filled),
    Payments(Res.drawable.ic_payments, Res.drawable.ic_payments_filled),
    Person(Res.drawable.ic_person, Res.drawable.ic_person_filled),
    PinDrop(Res.drawable.ic_pin_drop, Res.drawable.ic_pin_drop_filled),
    Remove(Res.drawable.ic_remove, Res.drawable.ic_remove),
    Restaurant(Res.drawable.ic_restaurant, Res.drawable.ic_restaurant),
    Sailing(Res.drawable.ic_sailing, Res.drawable.ic_sailing_filled),
    Schedule(Res.drawable.ic_schedule, Res.drawable.ic_schedule_filled),
    Search(Res.drawable.ic_search, Res.drawable.ic_search),
    Sell(Res.drawable.ic_sell, Res.drawable.ic_sell_filled),

    /** The Settings tab (M4-M8). */
    Settings(Res.drawable.ic_settings, Res.drawable.ic_settings_filled),
    Smartphone(Res.drawable.ic_smartphone, Res.drawable.ic_smartphone_filled),
    Star(Res.drawable.ic_star, Res.drawable.ic_star_filled),
    Storefront(Res.drawable.ic_storefront, Res.drawable.ic_storefront_filled),
    Sunny(Res.drawable.ic_sunny, Res.drawable.ic_sunny_filled),
    Timer(Res.drawable.ic_timer, Res.drawable.ic_timer_filled),

    /** Settings' language row (M4-M8). */
    Translate(Res.drawable.ic_translate, Res.drawable.ic_translate),
    Verified(Res.drawable.ic_verified, Res.drawable.ic_verified_filled),
    Visibility(Res.drawable.ic_visibility, Res.drawable.ic_visibility_filled),
    Waves(Res.drawable.ic_waves, Res.drawable.ic_waves),
    Badge(Res.drawable.ic_badge, Res.drawable.ic_badge_filled),

    /** The push pre-prompt's "first to book gets it" (M3-M5). */
    Bolt(Res.drawable.ic_bolt, Res.drawable.ic_bolt_filled),

    /**
     * A row that opens a page (M3-M0b, Profile): Material Symbols `chevron_right`, auto-mirrored, so it
     * points left in Arabic. The prototype swaps `chevron_left`/`chevron_right` by language only because
     * its icon font cannot mirror.
     */
    ChevronForward(Res.drawable.ic_chevron_right, Res.drawable.ic_chevron_right),

    /** The My trips tab (M3-M0b, the handoff's `confirmation_number`; M3-M0 drew [Backpack]). */
    ConfirmationNumber(Res.drawable.ic_confirmation_number, Res.drawable.ic_confirmation_number_filled),
    Delete(Res.drawable.ic_delete, Res.drawable.ic_delete_filled),

    /** The push pre-prompt's "no ads" (M3-M5). */
    DoNotDisturbOn(Res.drawable.ic_do_not_disturb_on, Res.drawable.ic_do_not_disturb_on_filled),
    Error(Res.drawable.ic_error, Res.drawable.ic_error_filled),
    HourglassTop(Res.drawable.ic_hourglass_top, Res.drawable.ic_hourglass_top),
    HowToReg(Res.drawable.ic_how_to_reg, Res.drawable.ic_how_to_reg_filled),
    LockPerson(Res.drawable.ic_lock_person, Res.drawable.ic_lock_person_filled),

    /** Profile's "Sign out" (M3-M0b); auto-mirrored upstream. */
    Logout(Res.drawable.ic_logout, Res.drawable.ic_logout),

    /** Alerts: the tab (M3-M0b), then Home's bell (M3-M6a). */
    Notifications(Res.drawable.ic_notifications, Res.drawable.ic_notifications_filled),
    PersonRemove(Res.drawable.ic_person_remove, Res.drawable.ic_person_remove_filled),
    RateReview(Res.drawable.ic_rate_review, Res.drawable.ic_rate_review_filled),
    SupportAgent(Res.drawable.ic_support_agent, Res.drawable.ic_support_agent),
    TravelExplore(Res.drawable.ic_travel_explore, Res.drawable.ic_travel_explore),

    /** The notifications page (M3-M6): a confirmed booking row. */
    CheckCircle(Res.drawable.ic_check_circle, Res.drawable.ic_check_circle_filled),

    /** The notifications page's error state (M3-M6). */
    CloudOff(Res.drawable.ic_cloud_off, Res.drawable.ic_cloud_off_filled),

    /** "Mark all as read" (M3-M6). */
    DoneAll(Res.drawable.ic_done_all, Res.drawable.ic_done_all),

    /** A notification's "Mark as read" / "Mark as unread" (M3-M6). */
    MarkEmailRead(Res.drawable.ic_mark_email_read, Res.drawable.ic_mark_email_read_filled),
    MarkEmailUnread(Res.drawable.ic_mark_email_unread, Res.drawable.ic_mark_email_unread_filled),

    /** A review that was not published (M3-M6, the notifications page). */
    VisibilityOff(Res.drawable.ic_visibility_off, Res.drawable.ic_visibility_off_filled),

    /** The hosts directory's sort menu (MV-M1). Directional upstream: its bars line up at the start. */
    Sort(Res.drawable.ic_sort, Res.drawable.ic_sort),

    /** The full-screen viewer's video controls and a video's badge in a gallery (MV-M3). Never mirrored (Google's own). */
    PlayArrow(Res.drawable.ic_play_arrow, Res.drawable.ic_play_arrow_filled),
    Pause(Res.drawable.ic_pause, Res.drawable.ic_pause_filled),

    /** Host mode's ticket scanner (M5-M5): the action, the torch, typing a reference, the camera refused. */
    QrCodeScanner(Res.drawable.ic_qr_code_scanner, Res.drawable.ic_qr_code_scanner),
    FlashlightOn(Res.drawable.ic_flashlight_on, Res.drawable.ic_flashlight_on_filled),
    FlashlightOff(Res.drawable.ic_flashlight_off, Res.drawable.ic_flashlight_off_filled),
    Keyboard(Res.drawable.ic_keyboard, Res.drawable.ic_keyboard_filled),
    NoPhotography(Res.drawable.ic_no_photography, Res.drawable.ic_no_photography_filled),

    /** Undoing a mistaken boarding (M5-M5). Directional upstream (auto-mirrored): its arrow points back in RTL. */
    Undo(Res.drawable.ic_undo, Res.drawable.ic_undo),

    /** The booker's note to the host (MN-M1): the booking form, the ticket, host mode's manifest rows. */
    StickyNote(Res.drawable.ic_sticky_note_2, Res.drawable.ic_sticky_note_2_filled),

    /** The guide profile (MG-M1): copy the invite code, add or change the photo. */
    ContentCopy(Res.drawable.ic_content_copy, Res.drawable.ic_content_copy_filled),
    AddAPhoto(Res.drawable.ic_add_a_photo, Res.drawable.ic_add_a_photo_filled),

    /**
     * The bottom bar's tabs: Solar's linear set, with its bold set when selected (iOS's tab bar uses the same images, from its
     * asset catalog). Thinner and softer than the Material Symbols the rest of the app uses, as the bar is the screen's
     * quietest chrome (Dec 2026).
     */
    TabHome(Res.drawable.ic_tab_home, Res.drawable.ic_tab_home_filled),
    TabMap(Res.drawable.ic_tab_map, Res.drawable.ic_tab_map_filled),
    TabHosts(Res.drawable.ic_tab_hosts, Res.drawable.ic_tab_hosts_filled),
    TabMyTrips(Res.drawable.ic_tab_my_trips, Res.drawable.ic_tab_my_trips_filled),
    TabProfile(Res.drawable.ic_tab_profile, Res.drawable.ic_tab_profile_filled),
    ;

    /** FILL 0, the prototype's default (`class="ms"`). */
    @Composable
    fun outlined(): ImageVector = vectorResource(outlinedRes)

    /** FILL 1 (`class="ms f"`). */
    @Composable
    fun filled(): ImageVector = vectorResource(filledRes)
}
