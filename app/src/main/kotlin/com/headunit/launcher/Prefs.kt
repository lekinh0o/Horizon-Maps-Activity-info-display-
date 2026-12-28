package com.headunit.launcher

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

/** Stable SharedPreferences names. Keep these values unchanged to preserve existing user settings. */
internal object PreferenceKeys {
    const val API_KEY = "apikey"
    const val MAP_STYLE = "mapstyle"
    const val MAP_DETAIL = "mapdetail"
    const val MAP_LITE = "maplite"
    const val GOOGLE_API_KEY = "gkey"
    const val MAPBOX_PROMPT = "mbprompt"
    const val MAPBOX_PROMPTED = "mbprompted"
    const val MAPBOX_MIGRATED = "mbmigrated"
    const val LOCATOR = "locator"
    const val LOCATOR_IMAGE = "locimg"
    const val LOCATOR_IMAGE_TURNS = "locimgturn"
    const val LOCATOR_IMAGE_CIRCLE = "locimgcircle"
    const val LOCATOR_IMAGE_CLEAR = "locimgclear"
    const val MODEL_SHAPE = "modelshape"
    const val MODEL_GLOW = "modelglow"
    /** Your own 3D model: "<stamp>|<bytes>|<longest side>|<file name>" (the file itself is in the app's storage). */
    const val OWN_MODEL = "ownmodel"
    /** How far your own 3D model is turned, in degrees, so it points the way you drive. */
    const val MODEL_TURN = "modelturn"
    const val CAR_COLOUR = "carcolour"
    const val ARROW_COLOUR = "arrowcolour"
    const val TRAFFIC = "traffic"
    const val SATELLITE = "satellite"
    const val BUILDINGS_3D = "buildings3d"
    const val SIGNALS = "signals"
    const val HAZARD_ICONS = "hazardicons"
    const val LAMPS = "lamps"
    const val TREES = "trees"
    const val PATHS = "paths"
    const val RAIN_RADAR = "radar"
    const val RAIN_EFFECTS = "rainfx"
    /** Settings > Weather: which kinds of weather are shown on the map (with live weather on). */
    const val WX_RAIN = "wxrain"
    const val WX_SNOW = "wxsnow"
    const val WX_FOG = "wxfog"
    const val MAP_FPS = "mapfps"
    const val UI_SCALE = "uiscale"
    const val UI_AUTO_SCALE = "uiauto"
    /** One-time migration marker for the 85%-based UI scale baseline. */
    const val UI_SCALE_BASELINE_V2 = "uiscalebaselinev2"
    const val SOUND_MODE = "soundmode"
    /** Spoken turns on a walk or ride (on by default). */
    const val WALK_VOICE = "walkvoice"
    const val FUEL_TYPE = "fueltype"
    const val PACK_REGION = "packregion"
    const val ETA_NUMBER = "etanum"
    const val ETA_NAME = "etaname"
    const val LANE_STYLE = "lanestyle"
    const val LANE_STRIP = "lanestrip"
    const val THEN_MODE = "thenmode"
    const val THEN_STYLE = "thenstyle"
    const val MAIN_CARD_SIZE = "maincardsize"
    const val MAIN_TEXT_SIZE = "maintextsize"
    const val MAIN_SPEED_SIZE = "mainspeedsize"
    const val MAIN_BUTTON_SIZE = "mainbuttonsize"
    const val MAIN_ARROW_SIZE = "mainarrowsize"
    const val CAR_CARD_SIZE = "carcardsize"
    /** The turn card's arrow, height and width (%), on the phone / head unit and on Android Auto (ZarulOfficial #317). */
    const val TURN_ARROW = "turnarrow"
    const val TURN_HEIGHT = "turnheight"
    /** The full turn card (distance and exit on top, road under it) however far off the turn is, not one slim line beyond about 2 km (desko1973 #574). */
    const val TURN_FULL_FAR = "turnfullfar"
    const val TURN_WIDTH = "turnwidth"
    const val CAR_TURN_ARROW = "carturnarrow"
    const val CAR_TURN_HEIGHT = "carturnheight"
    const val CAR_TURN_WIDTH = "carturnwidth"
    /** The Overall size (percent) the car's turn card was sized at with its own sliders, which it then keeps; 0 = follows Overall size. */
    const val CAR_TURN_AT_SCALE = "carturnatscale"
    const val CAR_TEXT_SIZE = "cartextsize"
    const val CAR_SPEED_SIZE = "carspeedsize"
    /** The speed limit sign on the car screen, as a percentage of its usual size (pc4096: it looked too small beside the speedometer). */
    const val CAR_LIMIT_SIZE = "carlimitsize"
    const val CAR_BUTTON_SIZE = "carbuttonsize"
    const val CAR_ARROW_SIZE = "cararrowsize"
    const val MAP_THEME = "maptheme"
    const val MAP_COLOURS = "mapcolours"
    /** The map's lettering: "" = Mapbox's own (DIN Pro), or one of Mapbox's fonts (karthikeyansr: easier to read). */
    const val MAP_FONT = "mapfont"
    /** The Google Play testers invitation (GitHub edition): "never", or when to show it next (milliseconds); "" = not shown yet. */
    const val PLAY_INVITE = "playinvite"
    /** Your own places in the row next to Home and Work (the starred ones). */
    const val ROW_PLACES = "rowplaces"
    const val MAP_RESOLUTION = "mapres"
    const val MAPBOX_TOKEN = "mbtoken"
    /** Met Office Weather DataHub key (Site-Specific): current weather from the Met Office instead of Open-Meteo. */
    const val METOFFICE_KEY = "metofficekey"
    const val MAPBOX_AUTO_NETWORK = "mbautonet"
    const val MAPBOX_LOGO = "mblogo"
    const val ARROW_PERCENT = "arrowpct"
    /** The arrow's size when it hasn't been changed, in percent: 180 (it was 240, which looked too big on a fresh install, on head
     *  units and phones, and on Android Auto, whose arrow is worked out from it). */
    const val ARROW_PERCENT_DEFAULT = 180
    const val SPEED_SIZE = "speedsize"
    const val THEME = "theme"
    const val NIGHT_FROM = "nightfrom"
    const val DAY_FROM = "dayfrom"
    const val SETUP_DONE = "setupdone"
    const val OFF_MAP = "offmap"
    const val OFFLINE_MODE = "offlinemode"
    const val SHORTCUTS = "shortcuts"
    const val LIVE_ALTERNATIVES = "livealts"
    const val ALT_ROUTE_COLOUR = "altroutecolour"
    const val ROUTE_COLOUR = "routecolour"
    const val FASTER_ROUTE = "fasterroute"
    const val CAMERA_WARNINGS = "cameras"
    /** How speed cameras are warned about (#436): "both" (chime and voice), "voice", "chime" or "silent" (the screen only). */
    const val CAM_HOW = "camhow"
    /** The camera banner on screen as you come up to one (#436). */
    const val CAM_POPUP = "campopup"
    /** Upright screen: the trip sheet is slim; these keep a part of it showing all the time (all off to start with). */
    const val SHEET_BAR_FULL = "sheetbarfull"
    const val SHEET_NEXT_STOP = "sheetnextstop"
    const val SHEET_CHIPS = "sheetchips"
    const val SHEET_FUEL = "sheetfuel"
    /** Upright screen, home sheet: every notice shows when it's folded (off: the two most important, and how many more). */
    const val SHEET_ALL_NOTICES = "sheetallnotices"
    /** Upright screen, not on a route: the search bar at the bottom, within reach, instead of at the top (off to start with). */
    const val SEARCH_BOTTOM = "searchbottom"
    /** The car screen as last reported ("1801x809@240") and whether its dpi looks wrong for its size ("small", "large" or ""), written by the
     *  car's session and read by the phone, which asks once whether the text there is the right size. */
    const val CAR_SCREEN_KEY = "carscreenkey"
    const val CAR_DPI_DOUBT = "cardpidoubt"
    /** The car screen (its key) the question was last answered for. */
    const val CAR_DPI_ANSWERED = "cardpianswered"
    /** The map buttons at the bottom right, above or beside the speed, where a thumb reaches, instead of at the side or top (off to start with). */
    const val RAIL_REACH = "railreach"
    /** Say a new speed limit when it goes up too (off: only when it goes down). */
    const val LIMIT_UP_TOO = "limituptoo"
    /** Pop-ups for every warning (schools, bumps, weather…); off (the default) only cameras, sharp bends and traffic jams pop up. */
    const val ALL_POPUPS = "allpopups"
    /** The services list along the route: motorway services only, without rest and picnic areas (#437). */
    const val SERVICES_MW_ONLY = "svcmwonly"
    const val VOICE = "voice"
    const val TRIPS = "trips"
    const val PLACES_CUSTOM = "places_custom"
    const val PLACES_FAVOURITES = "places_fav"
    /** Settings > On the map: your favourites as stars on the map (#249). */
    const val FAVS_ON_MAP = "favsonmap"
    /** Size of the saved places on the map (Home, Work, favourites, starred places), in percent. */
    const val SAVED_ICON_SIZE = "savediconsize"
    const val PLACES_ROUTES = "places_routes"
    const val CAR_TRIP_BTNS = "car_trip_btns"
    /** Set once the Add stop button has been added to a trip card whose buttons were already picked by hand. */
    const val CAR_TRIP_STOP_ADDED = "car_trip_stop_added"
    const val CAR_TRIP_BTN_SIZE = "car_trip_btn_size"
    /** Android Auto split screen: the trip card as a "bar" along the bottom or a "column" on the left (GitHub). */
    const val CAR_SPLIT_TRIP = "car_split_trip"
    const val PLACES_RECENT = "places_recent"
    const val PLACES_SEEN = "places_seen"
    const val PLACE_PARKED = "place_parked"
    const val DRIVE = "drive"
    const val DISTANCE_UNIT = "distunit"
    const val TEMPERATURE_UNIT = "tempunit"
    const val TRAFFIC_WARNING = "warntol"
    /** The limit sign flashes when you're over by more than these (desko1973 #323): on, the margins in towns (limits up to
     *  60 km/h or 40 mph) and outside, and whether they're km/h / mph or % of the limit. */
    const val FLASH_OVER = "flashover"
    /** The speed limit's beeps and voice (over the limit, and when it changes) on or off on their own, the other alerts kept (testers). */
    const val LIMIT_SOUNDS = "limitsounds"
    /** Says "Slow down" after the beep for going over the limit (Dotancom #345). */
    const val SAY_SLOW_DOWN = "sayslowdown"
    /** Says "Slow down" when the driver's chosen top speed is reached (#345). */
    const val SAY_TOP_SPEED = "saytopspeed"
    /** The sound of the over-the-limit and top-speed alerts: "double" (the usual beep), "siren" or "buzz" (ILDEMONICO, #335). */
    const val SPEED_ALERT_SOUND = "speedalertsound"
    /** Keeps the speed alert going with the app in the background, with or without a route (ILDEMONICO, #335). */
    const val BG_SPEED_ALERT = "bgspeedalert"
    /** A top speed of your own (km/h, or mph in miles): a beep and "Slow down" when you reach it, whatever the limit. "0" is off (Dotancom #345). */
    const val ALERT_TOP_SPEED = "topspeed"
    /** The pop-up banner when the limit changes (karthikeyansr #328): off leaves the sign itself (it pulses) and the one on the route. */
    const val LIMIT_POPUP = "limitpopup"
    const val FLASH_TOWN = "flashtown"
    const val FLASH_OUT = "flashout"
    const val FLASH_PCT = "flashpct"
    const val RIBBON = "ribbon"
    const val LANE_VIEW = "laneview"
    const val JUNCTION_VIEW = "junctionview"
    /** How close the lane view and junction close-up come in: "-1" further, "0" usual, "1" closer, "2" closest (#415). */
    const val JUNCTION_ZOOM = "junctionzoom"
    /** Keeps the map close behind you, lane markings showing, the whole way on a route, not just near junctions (karthikeyansr-lgtm #573). Off by default. */
    const val CLOSE_VIEW = "closeview"
    const val PERFORMANCE_METER = "perfmeter"
    const val UPDATE_LAST_CHECK = "updlast"
    const val WHATS_NEW_SEEN_VERSION = "whatsnew_seen_version"
    /** The notes the What's new card last showed, so Settings › Version › What's new can bring them back (GitHub #149). */
    const val WHATS_NEW_LAST_NOTES = "whatsnew_last_notes"
    /** Every change the What's new card has already shown on this unit (one tidied line each), so it never shows one twice. */
    const val WHATS_NEW_SHOWN = "whatsnew_shown"
    const val AUTO_START_ROUTE = "autostartroute"
    const val AUTO_START_SECONDS = "autostartseconds"
    // Additional legacy keys centralised without changing their persisted names.
    const val AMBMAP = "ambmap"
    const val AMBREACT = "ambreact"
    const val ARRIVALFX = "arrivalfx"
    const val AVGZONES = "avgzones"
    const val AVOID_FERRY = "avoid_ferry"
    /** Keep off car trains (the Channel Tunnel shuttle, the Swiss and Austrian Alpine ones): Resul9704, #176 */
    const val AVOID_TRAIN = "avoid_train"
    /** A clock with the speedometer, for head units whose status bar is covered (bijindas) */
    const val CLOCK_MAP = "clockmap"
    /** Automatic backup (bijindas): the folder it goes to ("" = off), one file or a week of them, and when it last ran */
    const val AUTO_BACKUP_DIR = "autobackupdir"
    const val AUTO_BACKUP_KEEP = "autobackupkeep"
    const val AUTO_BACKUP_AT = "autobackupat"
    const val AVOID_MOTORWAY = "avoid_motorway"
    /** Avoid motorways only on short trips (with [AVOID_MOTORWAY] off), and how short, in metres in a straight line (#413). */
    const val AVOID_MOTORWAY_SHORT = "avoid_motorway_short"
    const val AVOID_MOTORWAY_UNDER = "avoid_motorway_under"
    const val AVOID_TOLL = "avoid_toll"
    const val AVOID_UNPAVED = "avoid_unpaved"
    /** Soft preference for higher-class roads in offline Valhalla car routes only. */
    const val PREFER_MAIN_ROADS = "prefer_main_roads"
    const val AVOIDZONES = "avoidzones"
    const val BREAKREMIND = "breakremind"
    const val BRIGHT = "bright"
    const val BUMPS = "bumps"
    const val CAMBANOBEY = "cambanobey"
    /** Countries whose "camera alerts are off here" message has already been shown (comma-separated codes): it's said once, ever. */
    const val CAMBAN_SEEN = "cambanseen"
    const val CARSCALE = "carscale"
    const val CARTHEME = "cartheme"
    const val CINEMATIC = "cinematic"
    const val CLEARVIEW = "clearview"
    const val COUNTRY = "country"
    const val COUNTRYDETECTED = "countrydetected"
    const val CRUISE = "cruise"
    /** "Heading E" after the road name in that pill (liamstears: a switch of its own). */
    const val CRUISE_HEADING = "cruise_heading"
    /** Where the road name goes while driving: "arrow" (under your arrow), "bottom" (a steady pill at the bottom) or "off" (#582). */
    const val ROAD_NAME_AT = "roadnameat"
    /** Petrol stations, chargers and car parks as their own icons on the map, which stay on while driving (#577). */
    const val POI_FUEL = "poifuel"
    const val POI_EV = "poiev"
    const val POI_PARK = "poipark"
    /** Known chains wear their own logo on the main map (Settings > On the map > Places on the map). */
    const val POI_LOGOS = "poilogos"
    /** A portrait screen with no route: just the search bar at the top, and your places, music and notices in a sheet along the bottom. */
    const val PORTRAIT_SHEET = "portraitsheet"
    const val DATAPROV = "dataprov"
    const val DATASNOOZE = "datasnooze"
    const val DEMO = "demo"
    const val DIMNIGHT = "dimnight"
    /** Dim the screen while the route goes through a tunnel, day or night (desko1973 #471). */
    const val DIMTUNNEL = "dimtunnel"
    const val DRIVELOCK = "drivelock"
    /** The media bar on the driving screen (Reddit, mrEnmi). */
    const val MEDIA_BAR = "media_bar"
    /** The Clean view button on the map: 0 full view, 2 map only. Value 1 is the retired Minimal view (#358). */
    const val CLEAN_VIEW = "cleanview"
    /** Map buttons switched off in Settings > Map buttons, comma separated (compass, report, sound, routes, clean, overview). Overview starts off. */
    const val RAIL_HIDDEN = "rail_hidden"
    const val DRIVESIMPLE = "drivesimple"
    const val EVMPK = "evmpk"
    const val EVPPK = "evppk"
    const val FACADES = "facades"
    const val FFID = "ffid"
    const val FFSECRET = "ffsecret"
    const val FLYOVER = "flyover"
    const val FORCESETUP = "forcesetup"
    const val FUELMPG = "fuelmpg"
    const val FUELPPL = "fuelppl"
    /** The fuel (or charging) the trip has really cost so far, on the trip card, and its total when you arrive (ZarulOfficial #316). */
    const val LIVE_FUEL = "livefuel"
    const val FURNITURE3D = "furniture3d"
    const val GLASS = "glass"
    /** Settings › Screen › App theme: "classic" (flat cards) or "horizon" (after Mapbox's navigation demo: flat panels, rounded-square buttons). */
    const val APP_STYLE = "appstyle"
    const val HABITS = "habits"
    const val HAZARDRADAR = "hazardradar"
    const val INCIDENTS = "incidents"
    const val KEEPON = "keepon"
    /** Phone: keep the screen on with no route too, for watching the traffic on the map (#369). */
    const val KEEPON_NOROUTE = "keepon_noroute"
    const val LAMPGAP = "lampgap"
    const val LANDMARKS3D = "landmarks3d"
    const val LANEMAP = "lanemap"
    /** How lanes show on the map: "lit" (the lane to use lit up; on motorways where the real lanes are known, the route line moves
     *  into it), "closeup" (a drawn picture of the junction's lanes in a corner of the map) or "sign" (a sign over the road). */
    const val LANE_MAP_STYLE = "lanemapstyle"
    const val LASTLAT = "lastlat"
    const val LASTLON = "lastlon"
    const val LIMITCHANGE = "limitchange"
    /** How a limit change is told: "both" chime then voice, "voice", "chime" (LIMITCHANGE off: not at all). */
    const val LIMITCHANGE_HOW = "limitchange_how"
    const val LIMITEST = "limitest"
    /** Show speed limits at all (Settings › Screen & sizes › Speed display); off hides the sign, the over-the-limit warnings and the signs on the map. */
    const val SHOW_LIMITS = "showlimits"
    /** Where the speed limit sign's figure comes from: "auto" (as before), "mapbox" or "tomtom" (#527, #562). */
    const val LIMIT_SOURCE = "limitsrc"
    const val LIVECARD = "livecard"
    const val MAPFAST = "mapfast"
    const val MAPSPEED = "mapspeed"
    const val MBAUTOROUTE = "mbautoroute"
    const val MBHOMEKM = "mbhomekm"
    const val MBLOOK = "mblook"
    const val MBREGIONS = "mbregions"
    const val NIGHTSKY = "nightsky"
    const val PACKINSTALLED = "packinstalled"
    const val PACKNAG = "packnag"
    const val PARKPROMPT = "parkprompt"
    const val PLACE_HOME = "place_home"
    const val PLANNED = "planned"
    const val POLICEALERTS = "policealerts"
    /** Warnings for the traffic service's "Police directing traffic" incidents (on by default; Settings > Alerts > Hazards). */
    const val POLICE_WARN = "policewarn"
    const val POLICEREP = "policerep"
    const val PREDICT = "predict"
    const val QUICKLIST = "quicklist"
    /** Turn card colour: green (usual), black, grey, navy, purple. */
    const val TURN_CARD_COLOUR = "turncardcolour"
    /** Road-name pill colour on the phone/car screen: "blue" (the usual blue, to start with) or "card" (follow the turn card). */
    const val ROAD_PILL_COLOUR = "roadpillcolour"
    /** Android Auto: search bar height, 70 to 100 per cent. */
    const val CAR_BAR_HEIGHT = "carbarheight"
    /** Search as you type (on), or only when you press the keyboard's search key (off). */
    const val SEARCH_AS_TYPE = "searchastype"
    /** The largest Overall size (%) the car screen last seen fits without a cramped layout (written by the car, shown in the setting). */
    const val CARSCALE_MAX = "carscale_max"
    /** Android Auto: the search bar, Home / Work and shortcuts drawn on the map (off for rotary-knob cars that can't tap them, #222). */
    const val CAR_MAPUI = "car_mapui"
    /** When one of your saved routes fits the trip (#321): "offer" (listed first, and picked), "start" (start on it straight away) or "off". */
    const val MY_ROUTES = "myroutes"
    /** On a phone, on a route: leaving the app keeps the map going in a small picture-in-picture window (Srikanth1022v #301). */
    const val PIP = "pip"
    /** The traffic colours on the route line and the route bar blend into each other instead of changing in steps (#334). */
    const val BLEND_TRAFFIC = "blendtraffic"
    /** Android Auto's cool running (TheDMAl #327): "off", "auto" (when the phone says it's getting hot) or "always". */
    const val CAR_COOL = "car_cool"
    /** Seconds without a touch before the search bar and places fold away on Android Auto ("0" = never; ZarulOfficial #315). */
    const val CAR_MAPUI_HIDE = "car_mapui_hide"
    /** Android Auto: the sound button (Sound on / Alerts only / Muted) on the map when not navigating. */
    const val CAR_SOUND_BTN = "car_soundbtn"
    /** The map in 3D (true) or flat 2D: remembered between drives, and shared by the phone / head unit and Android Auto. */
    const val VIEW_3D = "view3d"
    /** The donate card has been shown (it's shown once, a day or more after install). */
    const val DONATE_SHOWN = "donateshown"
    /** Your own normal zoom when not on a route, in zoom levels from the standard one (-2 to +2; 0 = standard). */
    const val DEFAULT_ZOOM = "defzoom"
    /** Off: the zoom stays put instead of following your speed and the junctions (GitHub #154). */
    const val AUTO_ZOOM = "autozoom"
    /** On: on a route, re-centre keeps the zoom you chose (pinch, + or -) instead of going back to automatic (GitHub #623). Off by default. */
    const val KEEP_ZOOM = "keepzoom"
    /** With no route, a round search button in the corner instead of the search bar and its buttons (GitHub #154). */
    const val SEARCH_BUTTON = "search_button"
    /** Clock times: "auto" (the device's own 12 / 24-hour setting), "12" or "24". */
    const val CLOCK = "clock"
    /** The + / - zoom last used when not on a route, kept for next time: on the phone / head unit, and on Android Auto. */
    const val FREE_ZOOM = "freezoom"
    const val FREE_ZOOM_CAR = "freezoomcar"
    /** North up (instead of the way you're heading) chosen last time: on the phone / head unit, and on Android Auto. */
    const val NORTH_UP = "northup"
    /** Number-plate (ALPR) cameras such as Flock's shown on the map (Settings > Map). */
    const val ALPR_CAMS = "alprcams"
    /** The map on the driver's display (Android Auto's instrument cluster), on cars that offer it. */
    const val CLUSTER_MAP = "clustermap"
    /** Card positions: the turn card's side ("auto" follows the steering wheel side, "left", "right"). */
    const val CARDS_SIDE = "cardsside"
    /** Card positions: the trip card ("auto" under the turn card, "left", "centre", "right"). */
    const val TRIP_POS = "trippos"
    /** Card positions: the speedometer's side ("auto" away from the cards, "left", "right"). */
    const val SPEED_SIDE = "speedside"
    /** Card positions on the Android Auto screen: the trip card and the speedometer. */
    const val CAR_TRIP_POS = "cartrippos"
    const val CAR_SPEED_SIDE = "carspeedside"
    /** Mapbox's HD roads: "auto" (on in the UK only), "on" or "off". */
    const val HD_ROADS = "hdroads"
    /** Whether the technical HD lane matching toast is shown during Demo mode (off by default). */
    const val HD_LANE_DIAGNOSTICS = "hdlanediag"
    /** Sharp bends: the yellow chevron stretch on the route and the warning before each. */
    const val BEND_WARN = "bendwarn"
    /** The headlight beam ahead of the arrow at night. */
    const val BEAM = "beam"
    /** On arrival: the building lit, its entrance marked and the walk from the car park. */
    const val ARRIVAL_PLACE = "arrivalplace"
    /** Chimes (speeding, limit change, cameras) as a percentage of full strength, on the voice's channel. */
    const val CHIME_VOL = "chimevol"
    /** On a wide screen, the arrow stays to the side when the cards fold away (instead of moving back to the middle). */
    const val ARROW_SIDE = "arrowside"
    /** The head unit's headlight setting (car_mode) reads the other way round on this unit. */
    const val LAMPS_INVERT = "lampsinvert"
    /** Legacy driver's display zoom choice (-2 to 1). Folded into CLUSTER_ZOOM_FINE by the cleaned-up menu;
     *  kept so an older backup still means the same zoom. */
    const val CLUSTER_ZOOM = "clusterzoom"
    /** Android Auto: use the car's own GPS (position and direction) when it gives one; off uses only the phone's (on by default). */
    const val CAR_GPS = "cargps"
    /** The writing on the driver's display (the turn, time left, distance and arrival): -1 smaller, 0 normal (bigger than it was), 1 larger, 2 largest. */
    const val CLUSTER_TEXT = "clustertext"
    /** Legacy turn-card position on the driver's display (0 to 100 percent of the room). Folded into
     *  CLUSTER_CARD_Y by the cleaned-up menu; kept so an older backup can be migrated exactly. */
    const val CLUSTER_CARD_POS = "clustercardpos"
    /** Legacy master switch for the driver's display style (on by default): on followed Settings > Map
     *  style in full, off kept Mapbox's plain driving map. Superseded by the four CLUSTER_STYLE_* choices
     *  below; kept so they can be derived from it without the display jumping, and so an older backup still
     *  means the same. Written in step with the choices whenever one is picked. */
    const val CLUSTER_SAME_LOOK = "clustersamelook"
    /** The driver's display's own map colours: "follow" (the main screen's, as they come) or any colour set
     *  from Settings > Map style ("mapbox", "horizon", "twilight", ..., "custom"). Absent until picked:
     *  until then it reads as "follow" while the legacy switch above is on, and as "mapbox" (the plain
     *  look it had) while it is off. */
    const val CLUSTER_STYLE_COLOURS = "clusterstylecolours"
    /** The driver's display's own lettering: "follow", "standard" (Mapbox's own) or a font name from
     *  MAP_FONTS. Absent until picked, derived from the legacy switch like the colours. */
    const val CLUSTER_STYLE_FONT = "clusterstylefont"
    /** The driver's display's own map source: "follow", "mapbox", "tomtom" or "osm". Absent until picked,
     *  derived from the legacy switch like the colours. */
    const val CLUSTER_STYLE_SOURCE = "clusterstylesource"
    /** The driver's display's own map detail ceiling: "follow", "full", "lite" or "lightest". Absent until
     *  picked it reads as "follow": the detail always followed Settings > Map style, even with the legacy
     *  switch off. CLUSTER_DETAIL (the 3D detail switch) still trims below this ceiling. */
    const val CLUSTER_STYLE_DETAIL = "clusterstyledetail"
    /** Driver's display map detail: "lite" (default, flat, as today) or "full" (the main screen's detail, with the 3D objects below). */
    const val CLUSTER_DETAIL = "clusterdetail"
    /** With full detail on the driver's display: its own 3D buildings (on by default), whatever the main screen is set to. */
    const val CLUSTER_BUILDINGS = "clusterbuildings"
    /** With full detail on the driver's display: its own trees (on by default), whatever the main screen is set to. */
    const val CLUSTER_TREES = "clustertrees"
    /** With full detail on the driver's display: its own street lamps (on by default), whatever the main screen is set to. */
    const val CLUSTER_LAMPS = "clusterlamps"
    /** With full detail on the driver's display: its own map extras (facades, 3D landmarks, paths, terrain, street furniture and clear view), on by default. */
    const val CLUSTER_EXTRAS = "clusterextras"
    /** Driver's display arrow size at each map zoom, as a percentage of the car screen's Arrow size (smaller far out, bigger
     *  close in; blended between zooms). Defaults 55/70/85/100/115 at zoom 13/14/15/16/17. */
    const val CLUSTER_ARROW_Z13 = "clusterarrowz13"
    const val CLUSTER_ARROW_Z14 = "clusterarrowz14"
    const val CLUSTER_ARROW_Z15 = "clusterarrowz15"
    const val CLUSTER_ARROW_Z16 = "clusterarrowz16"
    const val CLUSTER_ARROW_Z17 = "clusterarrowz17"
    /** The car model (the main screen's car, shape and colour) on the driver's display instead of the arrow (off by default). */
    const val CLUSTER_CAR_MODEL = "clustercarmodel"
    /** Alert pop-ups (speed, cameras, hazards) also on the driver's display (off by default). */
    const val CLUSTER_ALERTS = "clusteralerts"
    /** How an alert pop-up goes away, on every surface (one engine): "time" (the default, each
     *  kind's own time or the chosen one below), "pass" (a target alert stays until you pass
     *  its point) or "dist" (it only shows inside the chosen distance). Read by the engine;
     *  the controls land with the new banner. */
    const val ALERT_DISMISS = "alertdismiss"
    /** The chosen alert time in seconds for every kind, 3..60; 0 = automatic, each kind's own
     *  time as it has always been (the default). Only read while ALERT_DISMISS is "time", and
     *  as the fallback for an alert with no target in the other modes. */
    const val ALERT_TIME_SEC = "alerttimesec"
    /** "Show from" distance in metres for ALERT_DISMISS "dist", 100..1500 in 50 m steps
     *  (500 to start with): the alert appears inside it and the bar runs from it to 0. */
    const val ALERT_DIST_M = "alertdistm"
    /** Several alerts at once: "queue" (the default, one showing and the rest waiting) or
     *  "pile" (up to three showing, nearest target first). */
    const val ALERT_STACK = "alertstack"
    /** Where the alert pill sits: 20 px nudges from where it has always sat, centred under
     *  the turn card (or at the top with no card showing), 0,0 to start with so nothing
     *  jumps, clamped inside the visible area. Shared by all three visual styles, as the
     *  pill itself is. */
    const val CLUSTER_ALERT_PX = "clusteralertpx"
    const val CLUSTER_ALERT_PY = "clusteralertpy"
    /** The alert pill's colour by kind, as it has always been (on by default): red for
     *  cameras and limits, teal for zones, blue for plans and rain, amber for the rest.
     *  Off, every alert wears the one colour picked below instead. */
    const val CLUSTER_ALERT_COLOUR_BY_KIND = "clusteralertcolourbykind"
    /** The one alert pill colour ("#RRGGBB", the HUD red to start with), read only while
     *  the colour-by-kind switch above is off; light colours are shaded down on the
     *  display so the white writing stays readable, as the HUD card's fill is. */
    const val CLUSTER_ALERT_COLOUR = "clusteralertcolour"
    /** The speed limit sign in a corner of the driver's display (on by default): the road's limit
     *  as the main screen knows it, in all three visual styles; hidden while no limit is known. */
    const val CLUSTER_LIMIT_SIGN = "clusterlimitsign"
    /** Where the speed limit sign sits: 20 px nudges from the bottom left of the visible
     *  area, where it has always sat (0,0 to start with, so nothing jumps), clamped inside
     *  the visible area. Shared by all three visual styles, as the sign itself is. */
    const val CLUSTER_LIMIT_PX = "clusterlimitpx"
    const val CLUSTER_MAP_W = "clustermapw"
    const val CLUSTER_MAP_H = "clustermaph"
    /** Custom driver map dimensions on/off, in the header beside Show map and the visual
     *  style. Absent until first picked: born on when a width/height is already stored
     *  (picked before this switch existed), off - automatic - otherwise. Off keeps the
     *  stored size for when it comes back on. */
    const val CLUSTER_MAP_DIMS = "clustermapdims"
    /** The same window size, per visual style: Immersive HUD and Arrow HUD each keep
     *  their own, so resizing one style never resizes another. Until a style's own
     *  keys are first written it reads Classic's size above, as the shared size
     *  always behaved, so updating jumps nothing. */
    const val CLUSTER_HUD_MAP_W = "clusterhudmapw"
    const val CLUSTER_HUD_MAP_H = "clusterhudmaph"
    const val CLUSTER_HUD_MAP_DIMS = "clusterhudmapdims"
    const val CLUSTER_ARROW_MAP_W = "clusterarrowmapw"
    const val CLUSTER_ARROW_MAP_H = "clusterarrowmaph"
    const val CLUSTER_ARROW_MAP_DIMS = "clusterarrowmapdims"
    /** The display container (overlay): a neon rectangle the driver aligns
     *  to the car's physical display; while on it defines the useful area -
     *  map, card, timeline, mini map, alerts, sign and the HUDs all lay out
     *  inside it - and its frame and size draw in the phone preview and on
     *  the panel itself. Off by default; the key keeps its old outline name
     *  so a switch already on stays on. */
    const val CLUSTER_WINDOW_OUTLINE = "clusterwinoutline"
    /** The container's offset from the centre of the area the car shows, in
     *  px, moved 20 px a tap in both menus to align it to the glass. */
    const val CLUSTER_CONTAINER_X = "clustercontainerx"
    const val CLUSTER_CONTAINER_Y = "clustercontainery"
    /** The cluster surface the car last offered (the stream size, e.g.
     *  1024x384), written by the cluster itself: a picked window wider or
     *  taller than it is clamped there, so the preview clamps the same way
     *  and both keep the same proportion. Absent until the car connects. */
    const val CLUSTER_SURFACE_W = "clustersurfacew"
    const val CLUSTER_SURFACE_H = "clustersurfaceh"
    /** Text size per visual style, like the window size: Classic keeps CLUSTER_TEXT,
     *  Immersive and Arrow each their own once picked, Classic's until then. */
    const val CLUSTER_HUD_TEXT = "clusterhudtext"
    const val CLUSTER_ARROW_TEXT = "clusterarrowtext"
    /** The imported vehicle in 3D on the driver's display itself (Arrow HUD with no
     *  route), on by default when a model is imported; off, the waiting message
     *  stands there as it always did. */
    const val CLUSTER_VEHICLE_ON_PANEL = "clustervehicleonpanel"
    /** Arrow HUD's waiting face while no route guides: "phrase" (the waiting
     *  message), "media" (the imported video or GIF) or "vehicle" (the imported
     *  GLB in 3D, over the phrase). Absent until first picked: derived from
     *  CLUSTER_VEHICLE_ON_PANEL and whether a model is imported, exactly as
     *  the display behaved before this choice existed, so updating jumps
     *  nothing. Picking a face keeps that legacy switch in step (on only for
     *  "vehicle"), so an older backup still means the same. */
    const val CLUSTER_WAITING_FACE = "clusterwaitingface"
    /** The waiting video or GIF the driver imported: stamp|size|kind|name,
     *  the file itself in the app's storage (WaitingMedia). */
    const val CLUSTER_WAITING_MEDIA = "clusterwaitingmedia"
    /** The waiting video or GIF for day and for night, apart: each
     *  stamp|size|kind|name as above. The single file imported before
     *  this split reads as the night one, and either shows in the
     *  other's light until both are imported, so updating jumps
     *  nothing. */
    const val CLUSTER_WAITING_MEDIA_DAY = "clusterwaitingmediaday"
    const val CLUSTER_WAITING_MEDIA_NIGHT = "clusterwaitingmedianight"
    /** The display container frame's colour, cyan as it always was. */
    const val CLUSTER_CONTAINER_COLOUR = "clustercontainercolour"
    const val CLUSTER_LIMIT_PY = "clusterlimitpy"
    /** Where the turn card is anchored on the driver's display: "tl", "bl", "ct" (default, as it always was), "cb", "tr" or "br".
     *  CLUSTER_CARD_Y is the one up/down adjustment from that edge. */
    const val CLUSTER_CARD_ANCHOR = "clustercardanchor"
    /** The turn card's size on the driver's display, in percent (50 to 150, 100 as it always was). */
    const val CLUSTER_CARD_SIZE = "clustercardsize"
    /** Legacy route-timeline switch (off by default). Superseded by CLUSTER_ROUTE_MODE; kept so the mode can be
     *  derived from it (and from CLUSTER_MINIMAP) without the display jumping, and so an older backup still
     *  means the same. Written in step with the mode whenever the mode is picked. */
    const val CLUSTER_TIMELINE = "clustertimeline"
    /** Where the route timeline is anchored: same six places as the card ("cb" by default); one item per place, so picking the
     *  card's place swaps the two. */
    const val CLUSTER_TIMELINE_ANCHOR = "clustertimelineanchor"
    /** The one zoom adjustment on the driver's display, in hundredths of a zoom level (-290 to 320, in steps of 5;
     *  the menu shows steps). It includes the old CLUSTER_ZOOM choice once folded in. */
    const val CLUSTER_ZOOM_FINE = "clusterzoomfine"
    /** The driver's display map's tilt (pitch) in degrees, 0 (flat) to 75 (the map's own limit), 40 as it always was. */
    const val CLUSTER_PITCH = "clusterpitch"
    /** Where the car/arrow sits in the driver's display window, on the driver's own scale: X -20 (left) to +20
     *  (right), 0 centred; Y -10 (up) to +10 (down), -2 as it sits today at a 75-degree tilt. More negative Y
     *  lifts the locator away from the instrument panel's bottom information bar. */
    const val CLUSTER_CAR_X = "clustercarx"
    const val CLUSTER_CAR_Y = "clustercary"
    /** The same place in pixels of the reference window (1010x376), moved
     *  4 px a step: X -200..+200, Y -80..+80, -16 as it sits today. Absent,
     *  the old scale above reads across (one X step was about 10 px on the
     *  glass, one Y step about 8), so updating jumps nothing. */
    const val CLUSTER_CAR_X_PX = "clustercarxpx"
    const val CLUSTER_CAR_Y_PX = "clustercarypx"
    /** Legacy fine sideways nudge for the turn card, in percent of the visible area. Folded into
     *  CLUSTER_CARD_PX by the cluster (with the display's real geometry) the first time the card is
     *  placed; kept so an older backup still means the same place. */
    const val CLUSTER_CARD_DX = "clustercarddx"
    /** Legacy fine up/down nudge for the turn card. Folded into CLUSTER_CARD_Y by the cleaned-up menu. */
    const val CLUSTER_CARD_DY = "clustercarddy"
    /** Legacy up/down adjustment for the turn card, in percent of the visible height. Folded into
     *  CLUSTER_CARD_PY like CLUSTER_CARD_DX above. */
    const val CLUSTER_CARD_Y = "clustercardy"
    /** Where the turn card sits from its anchor on the driver's display, in pixels (0, 0 as anchored;
     *  +x right, +y down). The arrow buttons in the menus move it 20 px a tap; clamped so the card
     *  stays inside the visible area. Absent until the legacy percentages have been folded in. */
    const val CLUSTER_CARD_PX = "clustercardpx"
    const val CLUSTER_CARD_PY = "clustercardpy"
    /** Legacy fine nudges for the route timeline, in percent of the visible area. Folded into
     *  CLUSTER_TIMELINE_PX/PY by the cluster the first time the timeline is placed, like the card's. */
    const val CLUSTER_TIMELINE_DX = "clustertimelinedx"
    const val CLUSTER_TIMELINE_DY = "clustertimelinedy"
    /** Where the route timeline sits from its anchor, in pixels (0, 0 as anchored; +x right, +y
     *  down), moved 20 px a tap by the menus' arrow buttons, clamped inside the visible area. */
    const val CLUSTER_TIMELINE_PX = "clustertimelinepx"
    const val CLUSTER_TIMELINE_PY = "clustertimelinepy"
    /** Legacy route-mini-map switch (on by default). Superseded by CLUSTER_ROUTE_MODE, like CLUSTER_TIMELINE. */
    const val CLUSTER_MINIMAP = "clusterminimap"
    /** Which route view the driver's display shows while navigating: "timeline" (the route bar), "minimap"
     *  (the whole route in a corner), "both" or "none". Absent until picked: until then it is derived from the
     *  two legacy switches above, with their old defaults (timeline off, mini map on), so nothing jumps. */
    const val CLUSTER_ROUTE_MODE = "clusterroutemode"
    /** Which corner the route mini map sits in: "tl", "bl", "tr" (default) or "br". Top right by default,
     *  clear of the turn card (centre top) and the route timeline (centre bottom) as they come. */
    const val CLUSTER_MINIMAP_ANCHOR = "clusterminimapanchor"
    /** Where the route mini map sits from its corner, in pixels (0, 0 in the corner; +x right, +y
     *  down), moved 20 px a tap by the arrow buttons, clamped inside the visible area. */
    const val CLUSTER_MINI_PX = "clusterminipx"
    const val CLUSTER_MINI_PY = "clusterminipy"
    /** How see-through each glass background on the driver's display is, in percent (0 solid to 70,
     *  so the fill never drops under 30% opacity and the element cannot vanish). One per element:
     *  the turn card (the alert pill follows it), the route timeline capsule and the route mini map
     *  panel. Only the backgrounds fade; writing, arrows, track and route stay solid. Absent until
     *  the slider is first moved: until then each background keeps the look it always had (the card
     *  following the Glass panels setting, the capsule and panel lighter at night), and the slider
     *  starts at that look's value. Once set, the slider wins over Glass panels. */
    const val CLUSTER_CARD_ALPHA = "clustercardalpha"
    const val CLUSTER_TIMELINE_ALPHA = "clustertimelinealpha"
    const val CLUSTER_MINI_ALPHA = "clusterminialpha"
    /** Places on the driver's display map (its own OpenStreetMap layer, generic icons by kind):
     *  the master switch and one switch per kind. Fuel starts off: the map already draws its own
     *  petrol-station icons there, so this layer would only double them until asked. */
    const val CLUSTER_POI = "clusterpoi"
    const val CLUSTER_POI_FUEL = "clusterpoifuel"
    const val CLUSTER_POI_FASTFOOD = "clusterpoifastfood"
    const val CLUSTER_POI_BAKERY = "clusterpoibakery"
    const val CLUSTER_POI_CONVENIENCE = "clusterpoiconvenience"
    const val CLUSTER_POI_MALL = "clusterpoimall"
    const val CLUSTER_POI_PHARMACY = "clusterpoipharmacy"
    /** Brand logos on the driver's display places (the chain's own icon, fetched once and
     *  cached, as search results wear): on to start with, as a place with no known chain or
     *  no logo keeps its generic kind icon, so nothing is lost where there is no logo. */
    const val CLUSTER_POI_LOGOS = "clusterpoilogos"
    /** Light & 3D on the driver's display, its own switches (the main screen has its own in
     *  Settings > Light & 3D): the sun in its real place, flattening to 2D at turns, tilt with
     *  speed, circling the car when stopped and the traffic overview when stopped. All off to
     *  start with, as this display always behaved; circling and the overview take each other's
     *  place, as on the main screen. */
    const val CLUSTER_SUN = "clustersun"
    const val CLUSTER_FLAT_TURN = "clusterflatturn"
    const val CLUSTER_PITCH_SPEED = "clusterpitchspeed"
    const val CLUSTER_ORBIT = "clusterorbit"
    const val CLUSTER_TRAFFIC_VIEW = "clustertrafficview"
    /** The driver's display's visual style: "classic" (as it always looked, the default) or "hud"
     *  (Immersive HUD: the route, arrow and card in one glowing accent colour, day and night).
     *  Immersive HUD is a profile of its own, not a layer over the classic settings: while it is
     *  on, the display wears the HUD's own map (Mapbox's, near-black colours, flat lite detail,
     *  no buildings, trees, facades or place icons) at the HUD's own zoom and tilt below, and none
     *  of the classic choices (CLUSTER_STYLE_*, CLUSTER_ZOOM_FINE, CLUSTER_PITCH, the 3D switches,
     *  the transparency sliders) is read or written. Back to classic, everything is exactly as it
     *  was left, because nothing of it was ever overwritten to make the HUD look right. */
    const val CLUSTER_VISUAL_STYLE = "clustervisualstyle"
    /** The visual style by context instead of by hand: off to start with (the style picked
     *  above is the style, as always). On, the driver's display wears the day style by day
     *  and the night style by night - day and night as the main car screen has them (its
     *  Day / Night / phone / sun setting) - swapping live at the change, each profile
     *  exactly as it was left, because the swap only picks which profile shows and writes
     *  nothing of either. Arrow by day and Immersive by night to start with. */
    const val CLUSTER_AUTO_STYLE = "clusterautostyle"
    const val CLUSTER_DAY_STYLE = "clusterdaystyle"
    const val CLUSTER_NIGHT_STYLE = "clusternightstyle"
    /** The Immersive HUD accent colour ("#RRGGBB", amber to start with): the route line and its
     *  glow, the arrow, the turn card's edge and distance, the timeline and the mini map. */
    const val CLUSTER_HUD_COLOUR = "clusterhudcolour"
    /** The Immersive HUD's own zoom, in hundredths of a level over the usual distance, as
     *  CLUSTER_ZOOM_FINE is for classic: closer than classic by default, the reference's low,
     *  close camera. Only read while the HUD is on. */
    const val CLUSTER_HUD_ZOOM_FINE = "clusterhudzoomfine"
    /** The Immersive HUD's own tilt in degrees: steep by default, the reference's camera low over
     *  the road. Only read while the HUD is on. */
    const val CLUSTER_HUD_PITCH = "clusterhudpitch"
    /** How see-through the Immersive HUD's glass is, in percent (0 solid to 70), one value for
     *  the turn card, the alert pill, the route timeline and the mini map together. Only read
     *  while the HUD is on; the classic sliders keep their own values for classic. */
    const val CLUSTER_HUD_ALPHA = "clusterhudalpha"
    /** Places (the OpenStreetMap icons) in Immersive HUD: off to start with, so the flat map
     *  stays clean as the reference has it. Only read while the HUD is on. */
    const val CLUSTER_HUD_PLACES = "clusterhudplaces"
    /** Street lamps in Immersive HUD: on to start with, their glow part of the look, but they
     *  can be taken off the flat map for a cleaner picture. Only read while the HUD is on; the
     *  classic switch (CLUSTER_LAMPS) keeps its own value for classic. */
    const val CLUSTER_HUD_LAMPS = "clusterhudlamps"
    /** Where Arrow HUD's trip figures (time left, distance left, arrival) sit, apart from the
     *  big arrow and the turn's own distance: one of the card places ("tl", "bl", "ct", "cb",
     *  "tr", "br"), centre bottom to start with. Only read while Arrow HUD is on; the turn
     *  card's and timeline's places keep their own values for the other styles. */
    const val CLUSTER_ARROW_TOTAL_POS = "clusterarrowtotalpos"
    /** The trip pill's fine place: 20 px nudges from the place picked above (0,0 to start
     *  with, so nothing jumps), as the turn card's are. Only read while Arrow HUD is on. */
    const val CLUSTER_ARROW_TOTAL_PX = "clusterarrowtotalpx"
    const val CLUSTER_ARROW_TOTAL_PY = "clusterarrowtotalpy"
    /** Arrow HUD's big arrow, sized and placed by the driver as the turn card is: its size in
     *  percent of the size it has always had (50 to 200, 100 to start with) and its place as
     *  20 px nudges from where it has always sat, left of centre (0,0 to start with, so
     *  nothing jumps). Only read while Arrow HUD is on; the other styles keep their own. */
    const val CLUSTER_ARROW_HUD_SIZE = "clusterarrowhudsize"
    const val CLUSTER_ARROW_HUD_PX = "clusterarrowhudpx"
    const val CLUSTER_ARROW_HUD_PY = "clusterarrowhudpy"
    /** How far Arrow HUD's big arrow is laid back in perspective, in degrees (0 to 60):
     *  0 is the flat front-on arrow it has always been, so nothing jumps; more foreshortens
     *  it vertically and narrows its far end, as if lying on the road seen from the car.
     *  Only read while Arrow HUD is on. */
    const val CLUSTER_ARROW_HUD_TILT = "clusterarrowhudtilt"
    /** Arrow HUD's distance to the next turn and the road under it, one block: its size in
     *  percent (50 to 200, 100 to start with, on top of the text size) and its place as
     *  20 px nudges from where it has always sat, right of the arrow. Only read while
     *  Arrow HUD is on. */
    const val CLUSTER_ARROW_DIST_SIZE = "clusterarrowdistsize"
    const val CLUSTER_ARROW_DIST_PX = "clusterarrowdistpx"
    const val CLUSTER_ARROW_DIST_PY = "clusterarrowdistpy"
    /** The destination's address on the driver's display near arrival (on by default: it
     *  only shows in the last stretch and on arrival, so it costs nothing the rest of the
     *  trip). The address is the destination's own name/address as the search gave it. */
    const val CLUSTER_ARRIVAL_ADDR = "clusterarrivaladdr"
    /** Each driver-display element's width and height in percent, apart from each other:
     *  width scales it sideways (its writing, padding and wrap room together, so moving
     *  it always shows) and height scales its writing and rows. The element still wraps
     *  its content - a short street makes a narrower card than a long one at any width -
     *  so nothing is stretched empty and nothing is cut off.
     *  Absent until first moved: until then both read as the element's old one size
     *  (the card's, the Arrow arrow's and distance block's), or 100 for the elements that
     *  never had a size, so nothing jumps. The old size keys stay for older backups. */
    const val CLUSTER_CARD_W = "clustercardw"
    const val CLUSTER_CARD_H = "clustercardh"
    const val CLUSTER_ARROW_HUD_W = "clusterarrowhudw"
    const val CLUSTER_ARROW_HUD_H = "clusterarrowhudh"
    const val CLUSTER_ARROW_DIST_W = "clusterarrowdistw"
    const val CLUSTER_ARROW_DIST_H = "clusterarrowdisth"
    const val CLUSTER_ARROW_TOTAL_W = "clusterarrowtotalw"
    const val CLUSTER_ARROW_TOTAL_H = "clusterarrowtotalh"
    const val CLUSTER_MINI_W = "clusterminiw"
    const val CLUSTER_MINI_H = "clusterminih"
    const val CLUSTER_TIMELINE_W = "clustertimelinew"
    const val CLUSTER_TIMELINE_H = "clustertimelineh"
    const val CLUSTER_LIMIT_W = "clusterlimitw"
    const val CLUSTER_LIMIT_H = "clusterlimith"
    const val CLUSTER_ALERT_W = "clusteralertw"
    const val CLUSTER_ALERT_H = "clusteralerth"
    /** The shared elements' width/height in the Immersive HUD profile, apart from
     *  Classic's above: each style sizes the card, route line, mini map, speed sign
     *  and alert for itself, so switching styles never unsets the other. Absent until
     *  first moved in the HUD, they read as Classic's current values, so nothing jumps. */
    const val CLUSTER_HUD_CARD_W = "clusterhudcardw"
    const val CLUSTER_HUD_CARD_H = "clusterhudcardh"
    const val CLUSTER_HUD_MINI_W = "clusterhudminiw"
    const val CLUSTER_HUD_MINI_H = "clusterhudminih"
    const val CLUSTER_HUD_TIMELINE_W = "clusterhudtimelinew"
    const val CLUSTER_HUD_TIMELINE_H = "clusterhudtimelineh"
    const val CLUSTER_HUD_LIMIT_W = "clusterhudlimitw"
    const val CLUSTER_HUD_LIMIT_H = "clusterhudlimith"
    const val CLUSTER_HUD_ALERT_W = "clusterhudalertw"
    const val CLUSTER_HUD_ALERT_H = "clusterhudalerth"
    /** Split card (Waze-style): manoeuvre pill apart from the arrival pill, current
     *  road under the arrow. On by default as approved; off restores the one card.
     *  Each block has its own switch per style; the manoeuvre block keeps the card's
     *  place/position/size keys above (seeded, no jump), the arrival block has its
     *  own position and width/height per Classic/Immersive (Arrow keeps its trip
     *  pill keys). */
    const val CLUSTER_CARD_SPLIT = "clustercardsplit"
    const val CLUSTER_CARD_TURN_ON = "clustercardturnon"
    const val CLUSTER_HUD_CARD_TURN_ON = "clusterhudcardturnon"
    const val CLUSTER_ARROW_CARD_TURN_ON = "clusterarrowcardturnon"
    const val CLUSTER_CARD_TRIP_ON = "clustercardtripon"
    const val CLUSTER_HUD_CARD_TRIP_ON = "clusterhudcardtripon"
    const val CLUSTER_ARROW_CARD_TRIP_ON = "clusterarrowcardtripon"
    const val CLUSTER_CARD_TRIP_W = "clustercardtripw"
    const val CLUSTER_CARD_TRIP_H = "clustercardtriph"
    const val CLUSTER_HUD_CARD_TRIP_W = "clusterhudcardtripw"
    const val CLUSTER_HUD_CARD_TRIP_H = "clusterhudcardtriph"
    /** Current-road pill fixed under the locator arrow, as the main screen
     *  draws it (MapBinding.placeLocator): own switch and size per map style
     *  (Classic/Immersive), on at 100% to start with. Position is the
     *  locator's, as on the main screen - no nudge keys. */
    const val CLUSTER_ROAD_PILL_ON = "clusterroadpillon"
    const val CLUSTER_HUD_ROAD_PILL_ON = "clusterhudroadpillon"
    const val CLUSTER_ROAD_PILL_SIZE = "clusterroadpillsize"
    const val CLUSTER_HUD_ROAD_PILL_SIZE = "clusterhudroadpillsize"
    /** Fine turn-card writing size per map style (Classic/Immersive), percent
     *  on top of the coarse Text size; 100 until moved, so nothing jumps. */
    const val CLUSTER_CARD_TEXT_PCT = "clustercardtextpct"
    const val CLUSTER_HUD_CARD_TEXT_PCT = "clusterhudcardtextpct"
    const val CLUSTER_CARD_TRIP_PX = "clustercardtrippx"
    const val CLUSTER_CARD_TRIP_PY = "clustercardtrippy"
    const val CLUSTER_HUD_CARD_TRIP_PX = "clusterhudcardtrippx"
    const val CLUSTER_HUD_CARD_TRIP_PY = "clusterhudcardtrippy"
    /** Arrow HUD's arrival address card: its place as 20 px nudges from the top centre
     *  (0,0 to start with, clear of the arrow, the distance block and the trip pill) and
     *  its width/height percents, as the other elements'. Only read while Arrow HUD is on. */
    const val CLUSTER_ARROW_ADDR_PX = "clusterarrowaddrpx"
    const val CLUSTER_ARROW_ADDR_PY = "clusterarrowaddrpy"
    const val CLUSTER_ARROW_ADDR_W = "clusterarrowaddrw"
    const val CLUSTER_ARROW_ADDR_H = "clusterarrowaddrh"
    /** Arrow HUD with no route: the Polo breathing on the black screen (instead of
     *  the Immersive map it used to wear until a route guides). Its size in percent (50 to
     *  200, 100 to start with) and its place as 20 px nudges from the centre (0,0 to start
     *  with, so nothing jumps). Only read while Arrow HUD is on with no route guiding. */
    const val CLUSTER_ARROW_POLO_SIZE = "clusterarrowpolosize"
    const val CLUSTER_ARROW_POLO_PX = "clusterarrowpolopx"
    const val CLUSTER_ARROW_POLO_PY = "clusterarrowpolopy"
    /** The breathing Polo's view angle in degrees (40, front three-quarter, to start
     *  with; 0 is the side, 220 the rear three-quarter), its camera height (0 low,
     *  1 the usual, 2 high) and the breathing effect's size in percent (100 as
     *  approved, 0 still). Its lights, each "auto", "on" or "off": automatic is
     *  DRL alone by day and every light by night, following the display's day and
     *  night. Only read while Arrow HUD is on with no route guiding. */
    const val CLUSTER_ARROW_POLO_ANGLE = "clusterarrowpoloangle"
    const val CLUSTER_ARROW_POLO_CAM = "clusterarrowpolocam"
    const val CLUSTER_ARROW_POLO_BREATH = "clusterarrowpolobreath"
    /** Light post-processing for the vehicle 3D (perf etapa 3): smaller bloom, medium HDR buffer and a three-quarter-scale import confirmation. Off until picked, so quality stays as approved. */
    const val VEHICLE_LIGHT_POST = "vehiclelightpost"
    /** Show FPS badge on the car screen and the driver's display (perf: measure before tuning). Off until picked. */
    const val SHOW_FPS = "showfps"
    /** Performance profile, like a phone's: "quality" (exactly as before, until picked), "balanced" or
     *  "performance", for the car screen and the driver's display together. The panel may follow it
     *  ("follow", to start with) or wear its own. The profile only caps: individual controls keep
     *  their own values and meaning, and returning to quality restores today's behaviour whole. */
    const val PERF_PROFILE = "perfprofile"
    const val PERF_PROFILE_PANEL = "perfprofilepanel"
    /** Diagnostic log capture (Settings > Performance > Diagnostics): the app's own
     *  events and handled errors, redacted, in a ~2 MB ring file. Off until picked;
     *  while off nothing is written. Same switch on the phone and the car screen. */
    const val DIAG_LOG = "diaglog"
    const val CLUSTER_ARROW_POLO_HEADLIGHT = "clusterarrowpoloheadlight"
    const val CLUSTER_ARROW_POLO_DRL = "clusterarrowpolodrl"
    const val CLUSTER_ARROW_POLO_TAILLIGHT = "clusterarrowpolotaillight"
    /** The Polo's full lighting (the 3D model's own optical sets): fog light
     *  "auto"/"on"/"off" (off to start with, as the bumper wore only the DRL),
     *  indicators "off"/"left"/"right"/"hazard", brake and reverse switches, the
     *  master switch for the lights' breathing, and each main light's intensity
     *  in percent (100 as made). Headlight and taillight also take "breath" in
     *  their own keys above. Only read while Arrow HUD is on with no route. */
    const val CLUSTER_ARROW_POLO_FOG = "clusterarrowpolofog"
    const val CLUSTER_ARROW_POLO_INDICATOR = "clusterarrowpoloindicator"
    const val CLUSTER_ARROW_POLO_BRAKE = "clusterarrowpolobrake"
    const val CLUSTER_ARROW_POLO_REVERSE = "clusterarrowpoloreverse"
    const val CLUSTER_ARROW_POLO_LIGHTBREATH = "clusterarrowpololightbreath"
    const val CLUSTER_ARROW_POLO_HEAD_PCT = "clusterarrowpoloheadpct"
    const val CLUSTER_ARROW_POLO_DRL_PCT = "clusterarrowpolodrlpct"
    const val CLUSTER_ARROW_POLO_TAIL_PCT = "clusterarrowpolotailpct"
    /** The saved per-model lighting profile JSON (empty = automatic detection). */
    const val CLUSTER_ARROW_POLO_LIGHT_PROFILE = "clusterarrowpololightprofile"
    /** The fifteen fixed lighting ids' modes and intensities, as JSON
     *  objects keyed by id ("drl_l" to "auto", "low_beam_r" to 120).
     *  The pre-ids keys above are read once as the migration source
     *  and never written again. */
    const val CLUSTER_VEHICLE_LIGHT_MODES = "clustervehiclelightmodes"
    const val CLUSTER_VEHICLE_LIGHT_PCTS = "clustervehiclelightpcts"
    /** A vehicle GLB the driver imported (Import vehicle GLB): "stamp|size|name",
     *  empty when none was ever imported; whether it is the model in force
     *  instead of the built-in Polo; and its own saved lighting profile JSON
     *  (empty = automatic detection), kept apart from the Polo's so switching
     *  models never mixes their mappings. */
    const val CLUSTER_VEHICLE_IMPORTED = "clustervehicleimported"
    const val CLUSTER_VEHICLE_USE_IMPORTED = "clustervehicleuseimported"
    const val CLUSTER_VEHICLE_IMPORTED_PROFILE = "clustervehicleimportedprofile"
    /** The speed camera badge's size on the map, in percent (50 to 350, 100 as it always was). */
    const val CAM_SIZE = "camsize"
    /** Roadworks, closures and hazard signs on the map (50 to 300%; Strong_Force1302, Reddit). */
    const val HAZ_SIZE = "hazsize"
    /** The speed limit signs drawn on the route (50 to 250%, of a size half as big again as they used to be). */
    const val ROUTE_LIMIT_SIZE = "routelimsize"
    const val LIGHT_SIZE = "lightsize"
    /** Update downloaded data by itself (offline maps, town names): "wifi" (the default), "always" (mobile data too) or "off" (#428). */
    const val DATA_AUTO = "dataauto"
    /** The phone's battery level beside the speedometer on the car screen (off unless chosen; joel941703-hash #430). */
    const val CAR_PHONE_BATTERY = "carphonebattery"
    /** Moonlight at night: a low blue light with long shadows in place of Mapbox's flat night light. */
    const val MOONLIT = "moonlit"
    /** Night looks like dusk: the map keeps the evening light at night instead of going fully dark (off to start with). */
    const val NIGHT_AS_DUSK = "nightasdusk"
    /** Light and weather (Settings > Map look): night brightness and moon strength in percent (100 as Mapbox / as first made). */
    const val NIGHT_BRIGHT = "nightbright"
    /** How bright the day map is (%), as Night brightness is for the night one: the map options panel's slider sets whichever is showing. */
    const val DAY_BRIGHT = "daybright"
    const val MOON_STR = "moonstr"
    const val SHADOWS = "shadows"
    const val SUN_REAL = "sunreal"
    const val OVERCAST = "overcast"
    const val WEATHER_LIGHT = "weatherlight"
    /** "Match my car" colours: the car's interior lighting colour, and how strong (percent). */
    const val CAR_TINT = "cartint"
    const val CAR_TINT_STR = "cartintstr"
    /** The Custom theme: the theme it starts from, day and night colours (JSON, see [CustomLook]), route width in percent, saved themes. */
    const val CUSTOM_BASE = "custombase"
    const val CUSTOM_DAY = "customday"
    const val CUSTOM_NIGHT = "customnight"
    const val CUSTOM_ROUTE_W = "customroutew"
    const val CUSTOM_SAVED = "customsaved"
    /** Arrive on your side of the road (Mapbox and offline routes). */
    const val ARRIVE_SIDE = "arriveside"
    /** Mapbox's junction pictures at motorway junctions (only shown when Mapbox has them for the account). */
    const val JUNCTION_PICS = "junctionpics"
    /** Holding on the map shows what's there first (road, limit, area), with Go and Add as a stop. */
    const val WHATS_HERE = "whatshere"
    /** The next speed limit ahead, shown small beside the current one. */
    const val NEXT_LIMIT = "nextlimit"
    /** Tall 3D flags at the destination and your stops. */
    const val FLAGS_3D = "flags3d"
    /** Belisha beacons as 3D models (on) or the flat pictures (off) (#605). */
    const val BEACONS_3D = "beacons3d"
    /** Soft shading on hillsides. */
    const val HILLSHADE = "hillshade"
    /** Where the speed limit and speedometer sit, on the side away from the cards: "bottom" (as it always was), "middle" or "top". */
    const val SPEED_POS = "speedpos"
    /** The same for the Android Auto screen: "bottom" (the bottom corner), "middle" (under the turn card; the name is from when
     *  it was the middle of the right-hand side) or "top" (top right: in the corner itself while navigating, making way while
     *  Android Auto's buttons are showing there; under those buttons otherwise). */
    const val SPEED_POS_CAR = "speedposcar"
    /** The speedometer's look on the Android Auto screen: "app" (the same as the app: the ring or the block) or "compact"
     *  (a small dark pill with the limit sign and your speed side by side, easy to tuck into a corner). */
    const val CAR_SPEED_STYLE = "carspeedstyle"
    /** Set the first time a car passes a tap on its screen to the app (not every car does): only then can the app's own
     *  buttons stand in for Android Auto's (the trip card's red button for Stop). */
    const val CAR_TAPS_SEEN = "cartapsseen"
    /** The Home and Work buttons under the search bar (the app and the Android Auto screen alike): each can be left off. */
    const val HOME_BTN = "homebtn"
    const val WORK_BTN = "workbtn"
    /** Settings > Backup: put the API keys (TomTom, Mapbox, Met Office) in the backup file too. Off unless switched on: the file is plain text. */
    const val BACKUP_KEYS = "backupkeys"
    /** Electric car: still show the Fuel (petrol station) button on the map page. */
    const val EV_SHOW_FUEL = "evshowfuel"
    /** While navigating, the notification shows the next turn (arrow, distance, road) for launchers, watches and other screens. */
    const val TURN_NOTIF = "turnnotif"
    /** What routes are planned for: "car" or "lorry" (Settings > Routes > Vehicle), and the lorry's measurements:
     *  height, width and length in cm, weight and axle weight in tonnes x 10, and whether it carries hazardous goods. */
    const val VEHICLE = "vehicle"
    /** Top speed for arrival times (GitHub #134): the number, and whether it's in "mph" or "kmh"; 0 = off. */
    const val TOP_SPEED = "top_speed"
    const val TOP_SPEED_UNIT = "top_speed_unit"
    const val LORRY_HEIGHT = "lorryh"
    const val LORRY_WIDTH = "lorryw"
    const val LORRY_LENGTH = "lorryl"
    const val LORRY_WEIGHT = "lorryt"
    const val LORRY_AXLE = "lorryaxle"
    const val LORRY_HAZMAT = "lorryhaz"
    const val NORTH_UP_CAR = "northupcar"
    /** Stopped for 30 s: the map pulls back to a top-down view of the traffic round you. */
    const val STOPPED_OVERVIEW = "stopview"
    /** Circle the car when stopped (ZarulOfficial #376): on, after how many seconds, how fast ("slow" / "medium"), which way ("cw" / "ccw"). */
    const val ORBIT = "orbitstopped"
    const val ORBIT_AFTER = "orbitafter"
    const val ORBIT_SPEED = "orbitspeed"
    const val ORBIT_DIR = "orbitdir"
    /** Where you left the car, "lat,lon,time" (saved on the phone when Android Auto disconnects). */
    const val PARKED_SPOT = "parkedspot"
    /** When you were last driving (wall-clock ms), so "Park here" still shows if the app was closed just after you stopped (#485). */
    const val LAST_DRIVING = "lastdriving"
    /** Phone-to-car link: the pairing code, this device's part ("car" receives, "phone" sends), and the last message taken. */
    const val LINK_CODE = "linkcode"
    const val LINK_ROLE = "linkrole"
    const val LINK_LAST = "linklast"
    const val RAILFORD = "railford"
    const val REPORTS = "reports"
    /** Shared road reports (SharedReportSync): show other drivers' reports ("true"/"false"; unset: on, except in Lite mode), share
     *  your own ("yes"/"no"; unset: not asked yet), the types you've switched off, the random ID sent to the server, and the
     *  server's country rules as last received. */
    const val SHARED_SHOW = "sharedshow"
    const val SHARED_SEND = "sharedsend"
    const val SHARED_OFF = "sharedoff"
    const val SHARED_INSTALL = "sharedinstall"
    const val SHARED_RULES = "sharedrules"
    const val RESUME = "resume"
    const val ROADFAM = "roadfam"
    const val ROUTE_ECO = "route_eco"
    const val PREFER_SIMPLE = "prefer_simple"
    const val ROUTEBACK = "routeback"
    const val ROUTEBAR = "routebar"
    const val ROUTECHEVRONS = "routechevrons"
    const val ROUTEFLOW = "routeflow"
    const val ROUTETRAFFICONLY = "routetrafficonly"
    const val ROUTEWX = "routewx"
    const val SCHOOLS = "schools"
    const val SEARCHWITH = "searchwith"
    const val SERVICESCARD = "servicescard"
    const val SKYWEATHER = "skyweather"
    const val SMARTFUEL = "smartfuel"
    const val SMARTVOICE = "smartvoice"
    const val SNAPROAD = "snaproad"
    const val SPEEDRING = "speedring"
    /** Settings > Speed display > Big speed limit sign: the limit sign big where the speedometer was, your speed small beside it (ole1993). */
    const val SPEED_SWAP = "speedswap"
    const val SPEEDTILT = "speedtilt"
    const val SPEEDWARN = "speedwarn"
    const val STARTPOS = "startpos"
    const val SYSDARKSEEN = "sysdarkseen"
    const val TAPSELECT = "tapselect"
    const val TERRAIN = "terrain"
    const val TUNNELDIM = "tunneldim"
    const val TURN2D = "turn2d"
    const val TURNARROWS = "turnarrows"
    const val UKSIGNS = "uksigns"
    const val UPDCHECK = "updcheck"
    const val UPDSNOOZE = "updsnooze"
    const val WRONGWAY = "wrongway"
    const val WXADVICE = "wxadvice"
    const val ZEBRAS = "zebras"
    const val ZONEWARN = "zonewarn"
    const val TT_MAP_FIX = "ttmapfix"
    const val VOICE_CHANNEL = "voicechan"
    /** The music is paused while the voice speaks, instead of lowered (bluelions25 #338: lowered, but not low enough). */
    const val VOICE_PAUSES_MUSIC = "voicepausesmusic"
    /** The voice is made into a sound file and played by the app itself, like the chimes (bluelions25 #331). */
    const val VOICE_VIA_APP = "voiceviaapp"
    /** The neural voice (Piper, Brazilian Portuguese) instead of the system text-to-speech. Off unless switched on, and only once its voice is downloaded. */
    const val VOICE_PIPER = "voicepiper"
    /** Which Piper voice speaks: one of the Brazilian Portuguese four ("faber", the first
     *  and the default, "cadu", "edresson", "jeff") or "tugao" for European Portuguese.
     *  Each is downloaded on its own, once, and kept beside the others; picking another
     *  never deletes the one before, and a voice that isn't downloaded yet leaves the
     *  system voice to speak, as before. It only speaks in its own language: a Brazilian
     *  voice in a European Portuguese app (or the other way round) stays silent and the
     *  system voice carries on. */
    const val VOICE_PIPER_VOICE = "voicepipervoice"
    /** How fast the neural voice speaks, in percent of its natural pace (70 to 130, 100
     *  to start with, so nothing changes until it is moved). */
    const val VOICE_PIPER_SPEED = "voicepiperspeed"
    /** How much louder the voice the app plays itself is made, in dB (0 to 18; Mirrrik #362). */
    const val VOICE_GAIN = "voicegain"
    /** Where the voice and chimes come out: "auto" (wherever Android sends them) or "phone" (the phone's own speaker; benkkwok #314). */
    const val VOICE_OUT = "voiceout"
    const val APP_LANG = "applang"
    const val TANKERKOENIG_KEY = "tkkey"
    /** NSW FuelCheck (Australia: New South Wales and Tasmania): the API key and secret from api.nsw.gov.au. */
    const val NSW_FUEL_KEY = "nswkey"
    /** The 3D view's tilt in degrees on a wide screen, a tall screen and Android Auto (0 = Auto, as the app chooses). */
    const val TILT_WIDE = "tiltwide"
    const val TILT_TALL = "tilttall"
    const val TILT_CAR = "tiltcar"
    /** Full screen: the status and navigation bars hidden (off keeps a head unit's own bars showing). */
    const val FULLSCREEN = "fullscreen"
    const val NSW_FUEL_SECRET = "nswsecret"
    const val VOICE_ROADS = "voiceroads"
    /** Directions that name the traffic lights or stop sign at the turn ("At the traffic lights, turn right"), on the card and in the voice. */
    const val LANDMARK_DIRS = "landmarkdirs"
    const val AVOID_TOLL_COUNTRIES = "avoid_toll_cc"
    /** Also show a route without tolls when the fastest one has them (Luís Pedro Antunes). On unless switched off. */
    const val OFFER_NO_TOLL = "offernotoll"
    /** The town or district after the road name under the arrow, looked up online from Mapbox (GitHub #513). Off unless switched on. */
    const val ROAD_AREA = "roadarea"
    const val ROAD_NAME_SIZE = "roadnamesize"
    const val CAR_ROAD_NAME_SIZE = "carroadnamesize"
    const val CAR_MODEL = "carmodel"
    const val TRAFFIC_GREEN = "trafficgreen"
    const val STOP_SIGNS = "stopsigns"
    const val EV_BATTERY_KWH = "evbatt"
    const val EV_PCT_CARD = "evpctcard"
    const val EV_CHARGE_PCT = "evcharge"
    const val EV_MIN_ARRIVE = "evminarr"
    const val EV_MIN_KW = "evminkw"
    const val EV_PROVIDERS = "evproviders"
    /** Chargers along a route: the most minutes of detour to show, 0 for the usual (#343). */
    const val EV_DETOUR_MIN = "evdetourmin"
}

/**
 * Tiny observable key/value store (Compose-aware).
 * Every key has its own state, so changing one setting only redraws the screens that actually read that setting
 * (a single shared map would redraw everything that read any setting).
 */
/**
 * The app theme (Settings › Screen › App theme), readable from anywhere, the drawing helpers included. All [Prefs] share one set of
 * values, so any of them will do. Reading [rich] while drawing a screen redraws it when the setting changes.
 */
internal object AppLook {
    @Volatile var prefs: Prefs? = null
    val rich: Boolean get() = prefs?.s(PreferenceKeys.APP_STYLE, "classic") == "horizon"
}

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("drive_launcher", Context.MODE_PRIVATE)
    // values written often while driving (the "carry on with this trip" note, every 20 s) live in a small file of their own: saved
    // in the main file, each write rewrote every setting, past trip and familiar road there too
    private val spOften = ctx.applicationContext.getSharedPreferences("drive_launcher_often", Context.MODE_PRIVATE)
    // one set of values for the whole app: the phone's screen, the Android Auto screen and the services all see a change at once
    private val raw: HashMap<String, String> = synchronized(LOCK) {
        RAW ?: HashMap<String, String>().apply {
            sp.all.forEach { (k, v) -> put(k, v.toString()) }
            spOften.all.forEach { (k, v) -> put(k, v.toString()) }
        }.also { RAW = it }
    }
    private val states get() = STATES
    init { DeviceClass.init(ctx); AppLook.prefs = this }

    private companion object {
        val LOCK = Any()
        /** The API keys: only in a backup when asked for. */
        /** Kept in the small, often-written file (see spOften). */
        val OFTEN_KEYS = setOf(PreferenceKeys.RESUME)
        val SECRET_KEYS = setOf(PreferenceKeys.API_KEY, PreferenceKeys.MAPBOX_TOKEN, PreferenceKeys.GOOGLE_API_KEY, PreferenceKeys.METOFFICE_KEY,
            // (the random ID for shared reports: two phones restored from one backup shouldn't look like one phone to the server)
            PreferenceKeys.SHARED_INSTALL)
        var RAW: HashMap<String, String>? = null
        val STATES = ConcurrentHashMap<String, MutableState<String?>>()
        // The last vehicle-light JSON strings parsed and what they held, so
        // the tick does not re-parse the same text ~1000/s. Keyed by the raw
        // string itself: a changed string simply misses and is parsed (and
        // cached) afresh. Only the parsed overlay is cached - the legacy
        // settings each call folds under it are still read live, so those
        // keep applying the moment they change. One volatile reference to
        // the (raw, overlay) pair, swapped whole: a reader only trusts the
        // overlay when the pair's raw is exactly the string it holds, so a
        // race at worst re-parses - it can never pair one string with
        // another string's overlay.
        @Volatile var lightModesCache: Pair<String, Map<String, String>>? = null
        @Volatile var lightPctsCache: Pair<String, Map<String, Int>>? = null
    }

    // Fast path without the lock: this is read on every tick (~1000/s), and
    // once a key's state exists it never changes identity, so a plain
    // ConcurrentHashMap read is enough. Only the miss takes LOCK, where the
    // state is created from raw under the same lock put() writes raw with -
    // so the one MutableState per key is born holding the current value and
    // put() (which sets that same state's value) is seen by every reader and
    // recomposes Compose exactly as before.
    private fun state(k: String): MutableState<String?> =
        states[k] ?: synchronized(LOCK) { states.getOrPut(k) { mutableStateOf(raw[k]) } }

    fun s(k: String, d: String) = state(k).value ?: d
    fun b(k: String, d: Boolean) = state(k).value?.toBooleanStrictOrNull() ?: d
    fun i(k: String, d: Int) = state(k).value?.toIntOrNull() ?: d
    /** Whether a value has ever been stored under [k] (for one-time migrations that must tell "absent" from a default). */
    fun has(k: String) = state(k).value != null
    fun f(k: String, d: Float) = state(k).value?.toFloatOrNull() ?: d

    /** Settings › Turn card colour: what you picked, or with none picked blue in the Horizon theme and the road signs' colours in Classic. */
    fun turnCardColour(): String = s(PreferenceKeys.TURN_CARD_COLOUR, "signs")

    /** Settings › Road name colour: "blue" until picked, so the phone/car pill does not jump; "card" follows the turn card. */
    fun roadPillColour(): String = s(PreferenceKeys.ROAD_PILL_COLOUR, "blue").takeIf { it == "card" } ?: "blue"
    fun roadPillFollowsCard(): Boolean = roadPillColour() == "card"

    /**
     * The driver's display route view: "timeline", "minimap", "both" or "none". Until it is picked in the
     * menus it is derived from the two switches it replaced, with their old defaults (timeline off, mini map
     * on): both on reads as "both", only one on as that one, both off as "none", and a fresh install (neither
     * stored) as "minimap", exactly as the display behaved before. Read-only: nothing is written until the
     * driver picks a mode, so opening a menu never changes what the cluster shows.
     */
    fun clusterRouteMode(): String {
        val picked = s(PreferenceKeys.CLUSTER_ROUTE_MODE, "")
        if (picked == "timeline" || picked == "minimap" || picked == "both" || picked == "none") return picked
        val timeline = b(PreferenceKeys.CLUSTER_TIMELINE, false)
        val minimap = b(PreferenceKeys.CLUSTER_MINIMAP, true)
        return when {
            timeline && minimap -> "both"
            timeline -> "timeline"
            minimap -> "minimap"
            else -> "none"
        }
    }

    /** Whether the route timeline is part of the picked route view. */
    fun clusterShowsTimeline(): Boolean = clusterRouteMode().let { it == "timeline" || it == "both" }

    /** Whether the route mini map is part of the picked route view. */
    fun clusterShowsMiniMap(): Boolean = clusterRouteMode().let { it == "minimap" || it == "both" }

    /** Picks the route view, keeping the two legacy switches in step so an older backup (or a downgrade)
     *  still shows the same thing. */
    fun setClusterRouteMode(mode: String) {
        put(PreferenceKeys.CLUSTER_ROUTE_MODE, mode)
        put(PreferenceKeys.CLUSTER_TIMELINE, mode == "timeline" || mode == "both")
        put(PreferenceKeys.CLUSTER_MINIMAP, mode == "minimap" || mode == "both")
    }

    /**
     * The driver's display's own map style, one choice per part of Settings > Map style (colours,
     * lettering, map source, detail), each "follow" (the main screen's, live) or a value of its own.
     * Until a part is picked it is derived from the legacy Main screen colours switch, read-only, so
     * nothing jumps: switch on (or never touched) reads as "follow" everywhere, exactly as the display
     * behaved; switch off reads as the plain look it had then (Mapbox colours, standard lettering,
     * Mapbox's map), with the detail still following, as it always did.
     */
    fun clusterColoursChoice(): String =
        s(PreferenceKeys.CLUSTER_STYLE_COLOURS, "").takeIf { it.isNotEmpty() }
            ?: if (b(PreferenceKeys.CLUSTER_SAME_LOOK, true)) "follow" else "mapbox"

    fun clusterFontChoice(): String =
        s(PreferenceKeys.CLUSTER_STYLE_FONT, "").takeIf { it.isNotEmpty() }
            ?: if (b(PreferenceKeys.CLUSTER_SAME_LOOK, true)) "follow" else "standard"

    fun clusterSourceChoice(): String =
        s(PreferenceKeys.CLUSTER_STYLE_SOURCE, "").takeIf { it.isNotEmpty() }
            ?: if (b(PreferenceKeys.CLUSTER_SAME_LOOK, true)) "follow" else "mapbox"

    fun clusterDetailChoice(): String =
        s(PreferenceKeys.CLUSTER_STYLE_DETAIL, "").takeIf { it.isNotEmpty() } ?: "follow"

    /** The visual style picked for the driver's display: "classic" (as it always looked, the
     *  default), "hud" (Immersive HUD) or "arrow" (Arrow HUD: black, no map, the next turn's
     *  big neon arrow alone). Each is a profile of its own, so none unsets another. */
    fun clusterVisualStyle(): String =
        s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic").takeIf { it == "hud" || it == "arrow" } ?: "classic"

    /** Immersive HUD picked for the driver's display (the classic look until it is). */
    fun clusterHud(): Boolean = clusterVisualStyle() == "hud"

    /** Arrow HUD picked: while guiding, all black, no map, only the next change - a big
     *  neon arrow, its distance and road, and the trip figures apart at their own chosen
     *  place; with no route guiding, the Polo breathes on the black instead, so
     *  the display is never a waiting arrow. It shares the Immersive HUD accent colour below,
     *  so the colour picked once is the colour in both. */
    fun clusterArrowHud(): Boolean = clusterVisualStyle() == "arrow"

    /** The style by context is on: day and night each wear their own picked style. */
    fun clusterAutoStyle(): Boolean = b(PreferenceKeys.CLUSTER_AUTO_STYLE, false)
    fun clusterDayStyle(): String =
        s(PreferenceKeys.CLUSTER_DAY_STYLE, "arrow").takeIf { it == "hud" || it == "arrow" || it == "classic" } ?: "arrow"
    fun clusterNightStyle(): String =
        s(PreferenceKeys.CLUSTER_NIGHT_STYLE, "hud").takeIf { it == "hud" || it == "arrow" || it == "classic" } ?: "hud"

    /** The style the driver's display actually wears now: by context when that is on and
     *  day-or-night is known ([night] as the main car screen has it), the style picked by
     *  hand otherwise - so with the context switch off, or before the light is known,
     *  nothing changes from how it has always behaved. */
    fun clusterEffectiveStyle(night: Boolean?): String =
        if (clusterAutoStyle() && night != null) (if (night) clusterNightStyle() else clusterDayStyle())
        else clusterVisualStyle()

    /** Every style the menus must offer controls for: the one picked by hand, plus both
     *  context styles while the context switch is on, so each profile can be set up
     *  without waiting for its half of the day. */
    fun clusterStylesInUse(): Set<String> =
        if (clusterAutoStyle()) setOf(clusterVisualStyle(), clusterDayStyle(), clusterNightStyle())
        else setOf(clusterVisualStyle())

    /** The Piper voice picked (faber until another is) and its pace in percent. */
    fun piperVoiceId(): String =
        s(PreferenceKeys.VOICE_PIPER_VOICE, "faber").takeIf { it in setOf("faber", "cadu", "edresson", "jeff", "tugao") } ?: "faber"
    fun piperSpeedPct(): Int = i(PreferenceKeys.VOICE_PIPER_SPEED, 100).coerceIn(70, 130)

    /** Where Arrow HUD's trip figures sit (centre bottom until another place is picked). */
    fun clusterArrowTotalPos(): String =
        s(PreferenceKeys.CLUSTER_ARROW_TOTAL_POS, "cb").takeIf { it in setOf("tl", "bl", "ct", "cb", "tr", "br") } ?: "cb"

    /** Arrow HUD's big arrow and its distance block, each at the size picked for it (the
     *  size they have always had until then); their places are read as the 20 px nudges
     *  themselves, as the card's are. */
    fun clusterArrowHudSize(): Int = i(PreferenceKeys.CLUSTER_ARROW_HUD_SIZE, 100).coerceIn(10, 200)
    /** The big arrow's perspective tilt in degrees (flat until another angle is picked). */
    fun clusterArrowHudTilt(): Int = i(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, 0).coerceIn(0, 60)
    fun clusterArrowDistSize(): Int = i(PreferenceKeys.CLUSTER_ARROW_DIST_SIZE, 100).coerceIn(10, 200)
    /** One element's width/height percents: each absent one reads as [legacy] (the old one
     *  size, or 100 where there never was one), so splitting the size jumps nothing. */
    fun clusterCompWH(wKey: String, hKey: String, legacy: Int, lo: Int, hi: Int): Pair<Int, Int> =
        i(wKey, legacy).coerceIn(lo, hi) to i(hKey, legacy).coerceIn(lo, hi)
    fun clusterCardWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_CARD_W, PreferenceKeys.CLUSTER_CARD_H,
            i(PreferenceKeys.CLUSTER_CARD_SIZE, 100).coerceIn(10, 150), 10, 200)
    fun clusterArrowHudWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_ARROW_HUD_W, PreferenceKeys.CLUSTER_ARROW_HUD_H, clusterArrowHudSize(), 10, 200)
    fun clusterArrowDistWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_ARROW_DIST_W, PreferenceKeys.CLUSTER_ARROW_DIST_H, clusterArrowDistSize(), 10, 200)
    fun clusterArrowTotalWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_ARROW_TOTAL_W, PreferenceKeys.CLUSTER_ARROW_TOTAL_H, 100, 10, 200)
    fun clusterMiniWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_MINI_W, PreferenceKeys.CLUSTER_MINI_H, 100, 10, 200)
    fun clusterTimelineWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_TIMELINE_W, PreferenceKeys.CLUSTER_TIMELINE_H, 100, 10, 200)
    fun clusterLimitWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_LIMIT_W, PreferenceKeys.CLUSTER_LIMIT_H, 100, 10, 200)
    fun clusterAlertWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_ALERT_W, PreferenceKeys.CLUSTER_ALERT_H, 100, 10, 200)
    fun clusterArrowAddrWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_ARROW_ADDR_W, PreferenceKeys.CLUSTER_ARROW_ADDR_H, 100, 10, 200)
    /** The waiting Polo's size in Arrow HUD with no route (100 until another is picked). */
    fun clusterArrowPoloSize(): Int = i(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, 100).coerceIn(50, 200)

    /**
     * Arrow HUD's waiting face while no route guides: "phrase", "media" or
     * "vehicle". A picked face stands as picked, except "vehicle" with no
     * model imported and "media" with no file imported fall back to
     * "phrase" (the message that was always there without one). The old
     * drawn "neon" logo is gone: a face still picked as it lands on the
     * imported video or GIF when there is one, the phrase otherwise.
     * Until a face is picked it is derived, read-only,
     * from the switch it replaced: the imported vehicle over the phrase
     * when one is imported and that switch is on (its default), the phrase
     * alone otherwise - exactly as the display behaved before, so opening
     * a menu or updating changes nothing on the glass.
     */
    fun clusterWaitingFace(hasVehicle: Boolean, hasMedia: Boolean = false): String =
        when (val picked = s(PreferenceKeys.CLUSTER_WAITING_FACE, "")) {
            "phrase" -> picked
            "media", "neon" -> if (hasMedia) "media" else "phrase"
            "vehicle" -> if (hasVehicle) "vehicle" else "phrase"
            else -> if (hasVehicle &&
                b(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, true)) "vehicle"
                else "phrase"
        }

    /** Picks the waiting face, keeping the legacy vehicle switch in step
     *  (on only for "vehicle") so an older backup or a downgrade still
     *  shows the vehicle exactly when this face does. */
    fun setClusterWaitingFace(face: String) {
        val picked = face.takeIf { it == "phrase" || it == "media" ||
            it == "vehicle" } ?: return
        put(PreferenceKeys.CLUSTER_WAITING_FACE, picked)
        put(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, picked == "vehicle")
    }

    /** The breathing Polo's view angle (front three-quarter until another is picked). */
    fun clusterArrowPoloAngle(): Int = ((i(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, 40) % 360) + 360) % 360
    /** Its camera height: 0 low, 1 the usual, 2 high. */
    fun clusterArrowPoloCam(): Int = i(PreferenceKeys.CLUSTER_ARROW_POLO_CAM, 1).coerceIn(0, 2)
    /** The breathing effect's size in percent (100 as approved, 0 still). */
    fun clusterArrowPoloBreath(): Int = i(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, 100).coerceIn(0, 200)
    /** Light post-processing for the vehicle 3D; off (full quality) until picked. */
    fun vehicleLightPost(): Boolean = b(PreferenceKeys.VEHICLE_LIGHT_POST, false)
    /** FPS badge on both car surfaces; off until picked. */
    fun showFps(): Boolean = b(PreferenceKeys.SHOW_FPS, false)
    /** Diagnostic log capture; off until picked, nothing written while off. */
    fun diagLog(): Boolean = b(PreferenceKeys.DIAG_LOG, false)
    /** The general performance profile: "quality" until picked, so nothing jumps. */
    fun perfProfile(): String = s(PreferenceKeys.PERF_PROFILE, "quality")
        .takeIf { it == "quality" || it == "balanced" || it == "performance" } ?: "quality"
    /** The panel's own choice: "follow" until picked, or a profile of its own. */
    fun perfProfilePanelChoice(): String = s(PreferenceKeys.PERF_PROFILE_PANEL, "follow")
        .takeIf { it == "follow" || it == "quality" || it == "balanced" || it == "performance" }
        ?: "follow"
    /** The profile the driver's display actually wears. */
    fun perfProfilePanel(): String =
        perfProfilePanelChoice().takeIf { it != "follow" } ?: perfProfile()
    /** Car-screen map redraw ceiling by profile. Quality adds no ceiling of
     *  its own (today's automatic lands at 40; a frame rate picked by hand
     *  still wins whole), balanced caps at 35, performance at 30. */
    fun perfMapFpsCap(): Int = when (perfProfile()) {
        "balanced" -> 35; "performance" -> 30; else -> 60 }
    /** Car-screen camera beat ceiling by profile, same rule: quality uncapped
     *  (today's automatic is 30), balanced 30, performance 24. */
    fun perfCameraCap(): Int = when (perfProfile()) {
        "balanced" -> 30; "performance" -> 24; else -> 60 }
    /** Driver's-display pixel ratio factor by its profile (quality is the approved 1.3);
     *  read when the cluster map is made, so it applies on reconnect. */
    fun perfPanelPixelFactor(): Float = when (perfProfilePanel()) {
        "balanced" -> 1.15f; "performance" -> 1.0f; else -> 1.3f }
    /** The breathing size the profile allows: the picked value whole in quality,
     *  capped at 50 in balanced, still in performance. The stored value never moves. */
    fun effectiveBreath(): Int = when (perfProfilePanel()) {
        "balanced" -> minOf(clusterArrowPoloBreath(), 50)
        "performance" -> 0
        else -> clusterArrowPoloBreath() }
    /** One of the Polo's lights: "auto" (DRL alone by day, every light by night),
     *  "on" or "off"; automatic until another is picked. */
    fun clusterArrowPoloLight(key: String): String =
        s(key, "auto").takeIf { it == "on" || it == "off" || it == "breath" } ?: "auto"
    /** The fog light's mode: off until picked (the bumper wore only the DRL). */
    fun clusterArrowPoloFog(): String =
        s(PreferenceKeys.CLUSTER_ARROW_POLO_FOG, "off")
            .takeIf { it == "auto" || it == "on" } ?: "off"
    /** The indicators: off, left, right or hazard (front and rear together). */
    fun clusterArrowPoloIndicator(): String =
        s(PreferenceKeys.CLUSTER_ARROW_POLO_INDICATOR, "off")
            .takeIf { it == "left" || it == "right" || it == "hazard" } ?: "off"
    /** One main light's intensity in percent (100 as made). */
    fun clusterArrowPoloLightPct(key: String): Int = i(key, 100).coerceIn(0, 200)
    /** Whether that light is lit now, [night] being the display's day and night and
     *  [drl] the daytime running light (the one automatic keeps on by day). */
    fun clusterArrowPoloLightOn(key: String, night: Boolean, drl: Boolean): Boolean =
        when (clusterArrowPoloLight(key)) {
            "on", "breath" -> true
            "off" -> false
            else -> night || drl
        }
    /**
     * The fifteen fixed lighting ids' modes ("auto"/"on"/"off"/
     * "breath"/"blink"), keyed by id. Until an id is picked in the
     * new menus its mode is the old setting it came from - the old
     * headlight feeds both beams, the old indicator its side's two
     * lamps blinking, the old brake switch the three brake ids - so
     * updating moves nothing the driver had set. Automatic is the
     * old rule per id (see the lighting controller).
     */
    fun vehicleLightModes(): Map<String, String> {
        val head = clusterArrowPoloLight(
            PreferenceKeys.CLUSTER_ARROW_POLO_HEADLIGHT)
        val drl = clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_DRL)
        val tail = clusterArrowPoloLight(
            PreferenceKeys.CLUSTER_ARROW_POLO_TAILLIGHT)
        val brake = if (b(PreferenceKeys.CLUSTER_ARROW_POLO_BRAKE, false))
            "on" else "off"
        val indicator = clusterArrowPoloIndicator()
        fun turn(side: String) =
            if (indicator == side || indicator == "hazard") "blink" else "off"
        val modes = mutableMapOf(
            "drl_l" to drl, "drl_r" to drl,
            "high_beam_l" to head, "high_beam_r" to head,
            "low_beam_l" to head, "low_beam_r" to head,
            "turn_front_l" to turn("left"), "turn_rear_l" to turn("left"),
            "turn_front_r" to turn("right"), "turn_rear_r" to turn("right"),
            "brake_l" to brake, "brake_r" to brake,
            "brake_light_trunk" to brake,
            "tail_l" to tail, "tail_r" to tail,
        )
        // the saved overlay, parsed once per distinct raw string (above)
        val rawModes = s(PreferenceKeys.CLUSTER_VEHICLE_LIGHT_MODES, "")
        val cachedModes = lightModesCache
        val overlay = if (cachedModes != null && cachedModes.first == rawModes)
            cachedModes.second
        else {
            val parsed = mutableMapOf<String, String>()
            try {
                val saved = JSONObject(rawModes)
                for (key in saved.keys()) {
                    val mode = saved.optString(key)
                    if (mode in setOf("auto", "on", "off", "breath", "blink"))
                        parsed[key] = mode
                }
            } catch (e: Throwable) { }
            lightModesCache = rawModes to parsed
            parsed
        }
        for ((key, mode) in overlay) if (key in modes) modes[key] = mode
        return modes
    }

    /** The fifteen ids' intensities in percent, migrated like the modes. */
    fun vehicleLightPcts(): Map<String, Int> {
        val head = clusterArrowPoloLightPct(
            PreferenceKeys.CLUSTER_ARROW_POLO_HEAD_PCT)
        val drl = clusterArrowPoloLightPct(
            PreferenceKeys.CLUSTER_ARROW_POLO_DRL_PCT)
        val tail = clusterArrowPoloLightPct(
            PreferenceKeys.CLUSTER_ARROW_POLO_TAIL_PCT)
        val pcts = mutableMapOf(
            "drl_l" to drl, "drl_r" to drl,
            "high_beam_l" to head, "high_beam_r" to head,
            "low_beam_l" to head, "low_beam_r" to head,
            "turn_front_l" to 100, "turn_front_r" to 100,
            "turn_rear_l" to 100, "turn_rear_r" to 100,
            "brake_l" to 100, "brake_r" to 100, "brake_light_trunk" to 100,
            "tail_l" to tail, "tail_r" to tail,
        )
        val rawPcts = s(PreferenceKeys.CLUSTER_VEHICLE_LIGHT_PCTS, "")
        val cachedPcts = lightPctsCache
        val overlay = if (cachedPcts != null && cachedPcts.first == rawPcts)
            cachedPcts.second
        else {
            val parsed = mutableMapOf<String, Int>()
            try {
                val saved = JSONObject(rawPcts)
                for (key in saved.keys())
                    parsed[key] = saved.optInt(key, 100).coerceIn(0, 200)
            } catch (e: Throwable) { }
            lightPctsCache = rawPcts to parsed
            parsed
        }
        for ((key, pct) in overlay) if (key in pcts) pcts[key] = pct
        return pcts
    }

    /** Set one id's mode, or every id of a conjugated group at once. */
    fun putVehicleLightModes(ids: Collection<String>, mode: String) {
        val modes = vehicleLightModes().toMutableMap()
        for (id in ids) if (id in modes) modes[id] = mode
        put(PreferenceKeys.CLUSTER_VEHICLE_LIGHT_MODES,
            JSONObject(modes as Map<*, *>).toString())
    }

    /** Set one id's intensity, or a whole group's at once. */
    fun putVehicleLightPcts(ids: Collection<String>, pct: Int) {
        val pcts = vehicleLightPcts().toMutableMap()
        for (id in ids) if (id in pcts) pcts[id] = pct.coerceIn(0, 200)
        put(PreferenceKeys.CLUSTER_VEHICLE_LIGHT_PCTS,
            JSONObject(pcts as Map<*, *>).toString())
    }
    /** The Immersive HUD profile's own width/height for the shared elements: until first
     *  moved there, each reads as Classic's current value, so opening the HUD jumps
     *  nothing; moving one writes only the HUD key, leaving Classic exactly as it was. */
    fun clusterHudCardWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_CARD_W, PreferenceKeys.CLUSTER_HUD_CARD_H, clusterCardWH().first, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_CARD_W)) it.first else clusterCardWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_CARD_H)) it.second else clusterCardWH().second) }
    fun clusterHudMiniWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_MINI_W, PreferenceKeys.CLUSTER_HUD_MINI_H, clusterMiniWH().first, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_MINI_W)) it.first else clusterMiniWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_MINI_H)) it.second else clusterMiniWH().second) }
    fun clusterHudTimelineWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_TIMELINE_W, PreferenceKeys.CLUSTER_HUD_TIMELINE_H, clusterTimelineWH().first, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_TIMELINE_W)) it.first else clusterTimelineWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_TIMELINE_H)) it.second else clusterTimelineWH().second) }
    fun clusterHudLimitWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_LIMIT_W, PreferenceKeys.CLUSTER_HUD_LIMIT_H, clusterLimitWH().first, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_LIMIT_W)) it.first else clusterLimitWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_LIMIT_H)) it.second else clusterLimitWH().second) }
    fun clusterHudAlertWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_ALERT_W, PreferenceKeys.CLUSTER_HUD_ALERT_H, clusterAlertWH().first, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_ALERT_W)) it.first else clusterAlertWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_ALERT_H)) it.second else clusterAlertWH().second) }
    /** Split card switches, per style so one style never unsets another. */
    fun clusterCardSplit(): Boolean = b(PreferenceKeys.CLUSTER_CARD_SPLIT, true)
    fun clusterCardTurnKey(style: String): String = when (style) {
        "hud" -> PreferenceKeys.CLUSTER_HUD_CARD_TURN_ON
        "arrow" -> PreferenceKeys.CLUSTER_ARROW_CARD_TURN_ON
        else -> PreferenceKeys.CLUSTER_CARD_TURN_ON }
    fun clusterCardTripKey(style: String): String = when (style) {
        "hud" -> PreferenceKeys.CLUSTER_HUD_CARD_TRIP_ON
        "arrow" -> PreferenceKeys.CLUSTER_ARROW_CARD_TRIP_ON
        else -> PreferenceKeys.CLUSTER_CARD_TRIP_ON }
    fun clusterCardTurnOn(style: String): Boolean = b(clusterCardTurnKey(style), true)
    fun clusterRoadPillKey(style: String): String =
        if (style == "hud") PreferenceKeys.CLUSTER_HUD_ROAD_PILL_ON else PreferenceKeys.CLUSTER_ROAD_PILL_ON
    fun clusterRoadPillSizeKey(style: String): String =
        if (style == "hud") PreferenceKeys.CLUSTER_HUD_ROAD_PILL_SIZE else PreferenceKeys.CLUSTER_ROAD_PILL_SIZE
    fun clusterRoadPillOn(style: String): Boolean = b(clusterRoadPillKey(style), true)
    fun clusterRoadPillSize(style: String): Int = i(clusterRoadPillSizeKey(style), 100).coerceIn(70, 200)
    fun clusterCardTextKey(style: String): String =
        if (style == "hud") PreferenceKeys.CLUSTER_HUD_CARD_TEXT_PCT else PreferenceKeys.CLUSTER_CARD_TEXT_PCT
    /** [style]'s fine card writing size, 70-150% in 5% steps, 100 to start. */
    fun clusterCardTextPct(style: String): Int = i(clusterCardTextKey(style), 100).coerceIn(70, 150)
    fun clusterCardTripOn(style: String): Boolean = b(clusterCardTripKey(style), true)
    fun clusterCardTripWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_CARD_TRIP_W, PreferenceKeys.CLUSTER_CARD_TRIP_H, 100, 10, 200)
    fun clusterHudCardTripWH(): Pair<Int, Int> =
        clusterCompWH(PreferenceKeys.CLUSTER_HUD_CARD_TRIP_W, PreferenceKeys.CLUSTER_HUD_CARD_TRIP_H, 100, 10, 200)
            .let { (if (has(PreferenceKeys.CLUSTER_HUD_CARD_TRIP_W)) it.first else clusterCardTripWH().first) to
                   (if (has(PreferenceKeys.CLUSTER_HUD_CARD_TRIP_H)) it.second else clusterCardTripWH().second) }

    /** The Immersive HUD accent colour, amber until another is picked; a malformed saved value
     *  (an edited backup) falls back to the amber rather than breaking the route's colour. */
    fun clusterHudColour(): String =
        s(PreferenceKeys.CLUSTER_HUD_COLOUR, "#FF9E00").takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#FF9E00"

    /** The one alert colour picked for the driver's display, red until another is picked;
     *  a malformed saved value falls back to the red, as the HUD colour does. */
    fun clusterAlertColour(): String =
        s(PreferenceKeys.CLUSTER_ALERT_COLOUR, "#FF4D5E").takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#FF4D5E"

    /** The Immersive HUD profile's own camera and glass, with the reference's look as the
     *  defaults: close in (zoom +1.4 levels over the usual), steep (68 degrees), glass a third
     *  see-through, no place icons. Read only while the HUD is on, so classic is never touched. */
    fun clusterHudZoomFine(): Int = i(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, 140).coerceIn(-290, 320)
    fun clusterHudPitch(): Int = i(PreferenceKeys.CLUSTER_HUD_PITCH, 68).coerceIn(0, 75)
    fun clusterHudAlpha(): Int = i(PreferenceKeys.CLUSTER_HUD_ALPHA, 35).coerceIn(0, 70)
    /** Driver map size in px; 0/absent = automatic (the visible area the car reports). */
    fun clusterMapW(): Int = i(PreferenceKeys.CLUSTER_MAP_W, 0).let { if (it == 0) 0 else it.coerceIn(400, 1440) }
    fun clusterMapH(): Int = i(PreferenceKeys.CLUSTER_MAP_H, 0).let { if (it == 0) 0 else it.coerceIn(200, 540) }
    /** Custom dimensions picked in the header: the switch itself once touched, and before
     *  that a stored width/height (from when the sliders lived on the Map tab) means on. */
    fun clusterMapDimsOn(): Boolean =
        if (has(PreferenceKeys.CLUSTER_MAP_DIMS)) b(PreferenceKeys.CLUSTER_MAP_DIMS, false)
        else clusterMapW() != 0 || clusterMapH() != 0
    /** One style's window-size keys (on, width, height); Classic's are the originals. */
    fun clusterDimsKeys(style: String): Triple<String, String, String> = when (style) {
        "hud" -> Triple(PreferenceKeys.CLUSTER_HUD_MAP_DIMS,
            PreferenceKeys.CLUSTER_HUD_MAP_W, PreferenceKeys.CLUSTER_HUD_MAP_H)
        "arrow" -> Triple(PreferenceKeys.CLUSTER_ARROW_MAP_DIMS,
            PreferenceKeys.CLUSTER_ARROW_MAP_W, PreferenceKeys.CLUSTER_ARROW_MAP_H)
        else -> Triple(PreferenceKeys.CLUSTER_MAP_DIMS,
            PreferenceKeys.CLUSTER_MAP_W, PreferenceKeys.CLUSTER_MAP_H)
    }
    /** [style]'s own window size: its keys once written, Classic's until then, so a
     *  style first resized starts from the size it already showed. */
    fun clusterMapW(style: String): Int {
        val k = clusterDimsKeys(style).second
        return if (style == "classic" || has(k)) i(k, 0).let { if (it == 0) 0 else it.coerceIn(400, 1440) }
        else clusterMapW()
    }
    fun clusterMapH(style: String): Int {
        val k = clusterDimsKeys(style).third
        return if (style == "classic" || has(k)) i(k, 0).let { if (it == 0) 0 else it.coerceIn(200, 540) }
        else clusterMapH()
    }
    fun clusterMapDimsOn(style: String): Boolean {
        val k = clusterDimsKeys(style).first
        return if (style == "classic" || has(k)) {
            if (has(k)) b(k, false)
            else clusterMapW(style) != 0 || clusterMapH(style) != 0
        } else clusterMapDimsOn()
    }
    /** The display container switch, shared by the phone and car menus. */
    fun clusterWindowOutline(): Boolean = b(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, false)
    /** The container frame's colour, cyan until another is picked. */
    fun clusterContainerColour(): String =
        s(PreferenceKeys.CLUSTER_CONTAINER_COLOUR, "#22D3EE")
            .takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#22D3EE"
    /** The container's offset from centre, in px, clamped to the glass. */
    /** The car/arrow place on the map in px, migrated from the old scale. */
    fun clusterCarXPx(): Int =
        if (has(PreferenceKeys.CLUSTER_CAR_X_PX))
            i(PreferenceKeys.CLUSTER_CAR_X_PX, 0).coerceIn(-200, 200)
        else i(PreferenceKeys.CLUSTER_CAR_X, 0).coerceIn(-20, 20) * 10
    fun clusterCarYPx(): Int =
        if (has(PreferenceKeys.CLUSTER_CAR_Y_PX))
            i(PreferenceKeys.CLUSTER_CAR_Y_PX, -16).coerceIn(-80, 80)
        else i(PreferenceKeys.CLUSTER_CAR_Y, -2).coerceIn(-10, 10) * 8
    fun clusterContainerXY(): Pair<Int, Int> =
        i(PreferenceKeys.CLUSTER_CONTAINER_X, 0).coerceIn(-720, 720) to
            i(PreferenceKeys.CLUSTER_CONTAINER_Y, 0).coerceIn(-270, 270)
    /** The cluster surface the car last offered, 0x0 until it connects. */
    fun clusterSurfaceWH(): Pair<Int, Int> =
        i(PreferenceKeys.CLUSTER_SURFACE_W, 0) to i(PreferenceKeys.CLUSTER_SURFACE_H, 0)
    /** [style]'s window as it really shows: the picked size (automatic is
     *  about 1010x376), clamped to the surface the car offered once known,
     *  exactly as the cluster clamps it - one proportion for the sliders,
     *  the preview and the panel. */
    fun clusterWindowWH(style: String): Pair<Int, Int> {
        // the container on defines the area itself, custom dimensions or not
        val on = clusterMapDimsOn(style) || clusterWindowOutline()
        var w = if (on && clusterMapW(style) != 0) clusterMapW(style) else 1010
        var h = if (on && clusterMapH(style) != 0) clusterMapH(style) else 376
        val (sw, sh) = clusterSurfaceWH()
        if (sw > 0) w = w.coerceAtMost(sw)
        if (sh > 0) h = h.coerceAtMost(sh)
        return w to h
    }
    /** One style's text-size key; Classic's is the original CLUSTER_TEXT. */
    fun clusterTextKey(style: String): String = when (style) {
        "hud" -> PreferenceKeys.CLUSTER_HUD_TEXT
        "arrow" -> PreferenceKeys.CLUSTER_ARROW_TEXT
        else -> PreferenceKeys.CLUSTER_TEXT
    }
    /** [style]'s text size (-1 smaller to 2 largest): its own once picked, Classic's
     *  until then, so splitting the setting jumps nothing. */
    fun clusterText(style: String): Int {
        val k = clusterTextKey(style)
        return if (style == "classic" || has(k)) i(k, 0).coerceIn(-1, 2)
        else i(PreferenceKeys.CLUSTER_TEXT, 0).coerceIn(-1, 2)
    }
    /** [style]'s text size as the factor the drawing multiplies by. */
    fun clusterTextScale(style: String): Float = when (clusterText(style)) {
        -1 -> 0.85f; 1 -> 1.15f; 2 -> 1.3f; else -> 1f
    }
    fun clusterHudPlaces(): Boolean = b(PreferenceKeys.CLUSTER_HUD_PLACES, false)
    fun clusterHudLamps(): Boolean = b(PreferenceKeys.CLUSTER_HUD_LAMPS, true)

    /** The colour set the driver's display map wears now: its own choice, or the main screen's while following. */
    fun clusterColours(): String =
        clusterColoursChoice().let { if (it == "follow") s(PreferenceKeys.MAP_COLOURS, "horizon") else it }

    /** The lettering the driver's display map wears now ("" is Mapbox's standard lettering). */
    fun clusterFont(): String = when (val f = clusterFontChoice()) {
        "follow" -> s(PreferenceKeys.MAP_FONT, "")
        "standard" -> ""
        else -> f
    }

    /** The map source the driver's display uses now, before the no-token and no-TomTom-key fallbacks. */
    fun clusterSource(): String =
        clusterSourceChoice().let { if (it == "follow") mapSource() else it }

    /**
     * The driver's display's effective map detail: its own detail choice (or the main screen's, while
     * following) is the ceiling, and its 3D detail switch can only trim below it. Full needs both (Full 3D
     * chosen and the switch on); Lightest stays lightest; anything else is lite. So the 3D switches there
     * never promise objects the chosen detail cannot draw, and this second map is never heavier than asked.
     */
    /** The detail ceiling for this display before its 3D switch trims it: its own choice, or the main screen's while following. */
    fun clusterDetailCeiling(): String = clusterDetailChoice().let { if (it == "follow") mapDetail() else it }

    fun clusterEffectiveDetail(): String = when (clusterDetailCeiling()) {
        "lightest" -> "lightest"
        "full" -> if (s(PreferenceKeys.CLUSTER_DETAIL, "lite") == "full") "full" else "lite"
        else -> "lite"
    }

    /** Picks one part of the driver's display style, keeping the legacy switch in step (on while colours,
     *  lettering and source all follow) so an older backup still shows the same. Picking Custom colours
     *  starts them from the colours showing now, as in Settings > Map style, without touching the main
     *  screen's own choice. Picking Full 3D detail also turns the 3D detail switch on, or the choice
     *  would do nothing until it was found. */
    fun setClusterStyle(key: String, value: String) {
        if (key == PreferenceKeys.CLUSTER_STYLE_COLOURS && value == "custom" && clusterColours() != "custom" &&
            s(PreferenceKeys.MAP_COLOURS, "horizon") != "custom") {
            put(PreferenceKeys.CUSTOM_BASE, clusterColours())
            put(PreferenceKeys.CUSTOM_DAY, ""); put(PreferenceKeys.CUSTOM_NIGHT, ""); put(PreferenceKeys.CUSTOM_ROUTE_W, 100)
        }
        put(key, value)
        if (key == PreferenceKeys.CLUSTER_STYLE_DETAIL && value == "full")
            put(PreferenceKeys.CLUSTER_DETAIL, "full")
        put(PreferenceKeys.CLUSTER_SAME_LOOK,
            clusterColoursChoice() == "follow" && clusterFontChoice() == "follow" && clusterSourceChoice() == "follow")
    }

    /**
     * Everything as JSON text (settings, saved places, logs...). The API keys go in only with [includeKeys] (Settings > Backup >
     * Include API keys): the file is plain text, so they're left out unless asked for.
     */
    fun exportJson(includeKeys: Boolean = false): String = synchronized(LOCK) {
        val o = JSONObject()
        raw.forEach { (k, v) -> if (includeKeys || k !in SECRET_KEYS) o.put(k, v) }
        o.toString(2)
    }

    /** Restores values from [exportJson] output; validates the complete file before changing settings. */
    fun importJson(text: String): Int {
        require(text.isNotBlank() && text.length <= 2 * 1024 * 1024) { "Backup is empty or too large" }
        val o = JSONObject(text)
        // Parse and validate everything first, so a malformed backup can never leave half the settings restored.
        val pending = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            require(k.isNotBlank() && k.length <= 200) { "Invalid setting name" }
            val value = o.get(k)
            require(value !is JSONObject && value !is org.json.JSONArray) { "Invalid setting value" }
            val text0 = if (value == JSONObject.NULL) "" else value.toString()
            // API keys are restored when the backup has them (it was made with "Include API keys"); an empty one in the file
            // never wipes a key that's already set here
            if (k in SECRET_KEYS && text0.isBlank()) continue
            pending[k] = text0
        }
        pending.forEach { (k, v) -> put(k, v) }
        return pending.size
    }

    fun put(k: String, v: Any) {
        val s = v.toString()
        // nothing changed: no disk write and nothing on screen is redrawn
        synchronized(LOCK) { if (raw[k] == s) return; raw[k] = s }
        state(k).value = s
        if (k in OFTEN_KEYS) {
            spOften.edit().putString(k, s).apply()
            // (moved over from the main file the first time it's written)
            if (sp.contains(k)) sp.edit().remove(k).apply()
        } else sp.edit().putString(k, s).apply()
    }
}

/**
 * The map source: whatever was picked in Settings; until something is picked, TomTom once a TomTom key has been entered
 * (otherwise this build's default).
 */
fun Prefs.mapSource(): String = when {
    // Horizon Maps on Play: the free version is OpenStreetMap's map; Plus is Mapbox's (TomTom's map tiles can't go through the key
    // server, so a TomTom choice shows Mapbox's)
    Plus.free -> "osm"
    Plus.offered -> s(PreferenceKeys.MAP_STYLE, BuildConfig.DEFAULT_MAP).let { if (it == "osm") "osm" else "mapbox" }
    else -> {
        // Left on automatic, the map follows the keys: Mapbox's when a Mapbox token is entered (whatever else is), TomTom's when
        // there is only a TomTom key, and OpenStreetMap's, which needs no key, when there is neither. Something picked in Settings
        // is used while it can work; a map whose key isn't there falls back the same way, so the map is never left empty
        val hasToken = MapboxRest.looksValid(MapboxRest.clean(s(PreferenceKeys.MAPBOX_TOKEN, "")))
        val hasTomTom = s(PreferenceKeys.API_KEY, "").ifBlank { BuildConfig.TOMTOM_API_KEY }.trim().let { it.isNotEmpty() && !it.startsWith("YOUR_") }
        val auto = if (hasToken) "mapbox" else if (hasTomTom) "tomtom" else "osm"
        when (s(PreferenceKeys.MAP_STYLE, "").let { if (it == "google") "mapbox" else it }) {
            "" -> auto
            "osm" -> "osm"
            "mapbox" -> if (hasToken) "mapbox" else auto
            "tomtom" -> if (hasTomTom) "tomtom" else auto
            else -> auto
        }
    }
}

/**
 * Saves the Mapbox token. When a token that works has just been added (there wasn't one), the map goes back to automatic, which is
 * Mapbox's map whatever other key is entered, even if OpenStreetMap or TomTom's had been picked while there was no key.
 */
fun Prefs.setMapboxToken(raw: String) {
    val t = MapboxRest.clean(raw)
    val had = MapboxRest.looksValid(MapboxRest.clean(s(PreferenceKeys.MAPBOX_TOKEN, "")))
    put(PreferenceKeys.MAPBOX_TOKEN, t)
    if (!had && MapboxRest.looksValid(t)) put(PreferenceKeys.MAP_STYLE, "")
}

/**
 * Once, on the first start after updating from a Horizon Nav from before the Mapbox map: switch the map to Mapbox (the old
 * TomTom / OpenStreetMap / Google choice was for the old map engine) and drop the Google key, which nothing uses now. Your places,
 * keys, settings and downloaded packs are all kept.
 */
fun Prefs.migrateToMapbox() {
    // a short prompt for the Mapbox key shows once after this update (new installs get it in setup instead, which clears it)
    if (!b(PreferenceKeys.MAPBOX_PROMPTED, false)) { put(PreferenceKeys.MAPBOX_PROMPT, true); put(PreferenceKeys.MAPBOX_PROMPTED, true) }
    if (!b(PreferenceKeys.MAPBOX_MIGRATED, false)) {
        put(PreferenceKeys.MAP_STYLE, "mapbox")
        put(PreferenceKeys.GOOGLE_API_KEY, "")
        put(PreferenceKeys.MAPBOX_MIGRATED, true)
    }
    // Once: adding a TomTom key used to switch the map to TomTom's flat map by itself, so the 3D buildings, models and lane
    // markings all vanished the moment people added their keys. Put those maps back to Mapbox (TomTom's map can still be picked
    // in Settings > Map; from now on the key is only used for search, routes and traffic).
    if (!b(PreferenceKeys.TT_MAP_FIX, false)) {
        if (s(PreferenceKeys.MAP_STYLE, "") == "tomtom") put(PreferenceKeys.MAP_STYLE, "mapbox")
        put(PreferenceKeys.TT_MAP_FIX, true)
    }
}

/**
 * Where the speedometer sits on the Android Auto screen, as one choice: "bl" / "br" (a bottom corner), "middle" (under the turn
 * card) or "top" (the top right corner). It's kept as two settings (SPEED_POS_CAR, and CAR_SPEED_SIDE for which bottom corner),
 * which used to be two separate choices in Settings, one of which did nothing unless the other was on Bottom.
 */
fun Prefs.carSpeedSpot(): String = when (s(PreferenceKeys.SPEED_POS_CAR, "bottom")) {
    "middle" -> "middle"
    "top", "corner" -> "top"
    // ("auto": away from the trip card, which is on the right only when it's been put there)
    else -> when (s(PreferenceKeys.CAR_SPEED_SIDE, "auto")) { "left" -> "bl"; "right" -> "br"; else -> if (s(PreferenceKeys.CAR_TRIP_POS, "auto") == "right") "bl" else "br" }
}

fun Prefs.setCarSpeedSpot(spot: String) {
    when (spot) {
        "bl" -> { put(PreferenceKeys.SPEED_POS_CAR, "bottom"); put(PreferenceKeys.CAR_SPEED_SIDE, "left") }
        "br" -> { put(PreferenceKeys.SPEED_POS_CAR, "bottom"); put(PreferenceKeys.CAR_SPEED_SIDE, "right") }
        else -> put(PreferenceKeys.SPEED_POS_CAR, spot)
    }
}

/** Saves a TomTom key. (It's used for search, routes and traffic; it no longer switches the map to TomTom's.) */
fun Prefs.setApiKey(k: String) {
    put(PreferenceKeys.API_KEY, k.trim())
}

/** The locator setting as the map takes it: its style and colour ("model" takes "<arrow|car>|<colour>"). */
fun Prefs.locatorSpec(): Pair<String, String> {
    val loc = locatorStyle()
    return when (loc) {
        "custom" -> loc to (s(PreferenceKeys.LOCATOR_IMAGE, "0") + "|" + (if (b(PreferenceKeys.LOCATOR_IMAGE_TURNS, true)) "1" else "0") + "|" + (if (b(PreferenceKeys.LOCATOR_IMAGE_CIRCLE, false)) "1" else "0") + "|" + (if (b(PreferenceKeys.LOCATOR_IMAGE_CLEAR, true)) "1" else "0"))
        "model" -> {
            // (your own model, but none saved: the arrow)
            val shape = s(PreferenceKeys.MODEL_SHAPE, "arrow").let { if (it == "own" && s(PreferenceKeys.OWN_MODEL, "").isBlank()) "arrow" else it }
            val carLike = shape != "arrow"
            loc to (shape + "|" + s(if (carLike) PreferenceKeys.CAR_COLOUR else PreferenceKeys.ARROW_COLOUR, if (carLike) "#F4F5F7" else "#F2F2F6") +
                "|" + (if (b(PreferenceKeys.MODEL_GLOW, true)) "1" else "0") +
                // your own model: its turn and which copy of the file
                (if (shape == "own") "|" + s(PreferenceKeys.MODEL_TURN, "0") + "|" + s(PreferenceKeys.OWN_MODEL, "").substringBefore('|') else ""))
        }
        "car" -> loc to s(PreferenceKeys.CAR_COLOUR, "#F4F5F7")
        else -> loc to s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6")
    }
}

/** Android Auto: how much smaller the arrow goes on a small screen, 1 on a big one (#367). Set by CarNav when the screen size is known. */
@Volatile var carScreenFit: Float = 1f

/**
 * The arrow's size on the Android Auto map: the app's arrow size, normalised for the smaller car surface (so the main app's
 * default doesn't make an enormous arrow there), times the car screen's own "Navigation arrow size".
 */
fun Prefs.carArrowScale(): Float =
    carScreenFit * ((s(PreferenceKeys.ARROW_PERCENT, PreferenceKeys.ARROW_PERCENT_DEFAULT.toString()).toIntOrNull() ?: PreferenceKeys.ARROW_PERCENT_DEFAULT) / 100f).coerceIn(0.6f, 5f) * 0.9f * (i(PreferenceKeys.CAR_ARROW_SIZE, 100).coerceIn(30, 180) / 100f)

/** Settings > Map > Map detail: "full", "lite" or "lightest" (the old "Light map" switch counts as lite). */
fun Prefs.mapDetail(): String = s(PreferenceKeys.MAP_DETAIL, if (b(PreferenceKeys.MAP_LITE, false) || !DeviceClass.strong()) "lite" else "full")

/** Your arrow: the real 3D model on a strong device, the 3D arrow (a picture of a 3D shape) on a weaker one, until you choose. */
// (the Horizon theme starts with the flat arrow, drawn as the big blue one in Mapbox's demo; a locator you've picked is kept)
fun Prefs.locatorStyle(): String = s(PreferenceKeys.LOCATOR, if (DeviceClass.strong()) "model" else "arrow")


/** Whether Mapbox's HD roads are wanted: the setting, or by itself only in the UK (elsewhere they could hide the ordinary streets). */
fun hdRoadsWanted(prefs: Prefs, country: String): Boolean = when (prefs.s(PreferenceKeys.HD_ROADS, "auto")) {
    "on" -> true
    "off" -> false
    else -> country.isBlank() || country.equals("GB", true)
}

/**
 * The weather code as the map shows it (rain or snow falling, the fog wash, the haze to the horizon): a kind switched off in
 * Settings > Weather is shown as plain overcast instead. (The light and weather advice still follow the real weather.)
 */
fun Prefs.mapWeather(code: Int?): Int? {
    val c = code ?: return null
    val off = when (c) {
        45, 48 -> !b(PreferenceKeys.WX_FOG, true)
        in 71..77, 85, 86 -> !b(PreferenceKeys.WX_SNOW, true)
        in 51..67, in 80..82, in 95..99 -> !b(PreferenceKeys.WX_RAIN, true)
        else -> false
    }
    return if (off) 3 else c
}

/**
 * The turn card's effective top colour, one resolver for the main screen's road-name
 * pill (when it follows the card), the Classic driver's display pill and its preview:
 * the picked colour, or with "Match road signs" the signs' colour for the country and
 * road, falling back to the usual green where the signs have no colour of their own.
 */
internal fun turnCardColourInt(choice: String, country: String?, onMotorway: Boolean?): Int = try {
    when (choice) {
        "black" -> 0xFF0A0A0A.toInt()
        "blue" -> 0xFF2F6BF6.toInt()
        "grey" -> 0xFF373A40.toInt()
        "navy" -> 0xFF142864.toInt()
        "purple" -> 0xFF462870.toInt()
        else -> (if (choice == "signs" && country != null)
            SignColours.card(country, onMotorway == true)?.first?.toInt() else null) ?: 0xFF127A6C.toInt()
    }
} catch (x: Exception) { 0xFF127A6C.toInt() }

internal fun turnCardColourInt(prefs: Prefs, country: String?, onMotorway: Boolean?): Int =
    turnCardColourInt(prefs.turnCardColour(), country, onMotorway)
