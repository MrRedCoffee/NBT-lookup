import net.querz.nbt.io.NBTUtil;
import net.querz.nbt.io.NamedTag;
import net.querz.nbt.io.NBTInputStream;
import net.querz.nbt.io.NBTOutputStream;
import net.querz.nbt.tag.*;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Minecraft Item Removal Tool
 * Removes specific items based on item ID and CustomModelData.
 * 
 * Build with Maven:
 *   mvn clean compile exec:java
 * 
 * Or compile manually:
 *   javac -cp "nbt-6.1.jar;mca-2.2.1.jar" RemoveItems.java
 *   java -cp ".;nbt-6.1.jar;mca-2.2.1.jar" RemoveItems
 */
public class RemoveItems {
    
    // =============================================================================
    // CONFIGURATION
    // =============================================================================
    
    private static final boolean DRY_RUN = false;
    private static final boolean DEBUG_MODE = false;
    private static final String WORLD_PATH = "C:\\Users\\Arthur\\Downloads\\aris\\world";
    
    // List of items to remove: each entry is {itemId, customModelData}
    // Set customModelData to null to match any item with that ID (regardless of CMD)
    // Set customModelData to 0 to match items WITHOUT any CustomModelData
    private static final List<TargetItem> TARGET_ITEMS = List.of(
        new TargetItem("minecraft:potion", 98522),
        new TargetItem("minecraft:potion", 98519),
        new TargetItem("minecraft:potion", 98523),
        new TargetItem("minecraft:paper", 1639),
        new TargetItem("minecraft:paper", 1640),
        new TargetItem("minecraft:paper", 1641),
        new TargetItem("minecraft:paper", 1642),
        new TargetItem("minecraft:paper", 1643),
        new TargetItem("minecraft:paper", 1644),
        new TargetItem("minecraft:paper", 1645),
        new TargetItem("minecraft:paper", 1646),
        new TargetItem("minecraft:paper", 1647),
        new TargetItem("minecraft:paper", 1648),
        new TargetItem("minecraft:paper", 1649),
        new TargetItem("minecraft:paper", 1650),
        new TargetItem("minecraft:paper", 1651),
        new TargetItem("minecraft:paper", 1652),
        new TargetItem("minecraft:paper", 1653),
        new TargetItem("minecraft:paper", 1679),
        new TargetItem("minecraft:paper", 1680),
        new TargetItem("minecraft:paper", 1681),
        new TargetItem("minecraft:paper", 1682),
        new TargetItem("minecraft:paper", 1683),
        new TargetItem("minecraft:paper", 1684),
        new TargetItem("minecraft:paper", 1685),
        new TargetItem("minecraft:paper", 1686),
        new TargetItem("minecraft:paper", 1687),
        new TargetItem("minecraft:paper", 1688),
        new TargetItem("minecraft:paper", 1689),
        new TargetItem("minecraft:paper", 1690),
        new TargetItem("minecraft:paper", 1691),
        new TargetItem("minecraft:paper", 1692),
        new TargetItem("minecraft:paper", 1695),
        new TargetItem("minecraft:paper", 10044),
        new TargetItem("minecraft:paper", 10045),
        new TargetItem("minecraft:paper", 10046),
        new TargetItem("minecraft:paper", 10047),
        new TargetItem("minecraft:paper", 10048),
        new TargetItem("minecraft:paper", 10049),
        new TargetItem("minecraft:paper", 10050),
        new TargetItem("minecraft:paper", 10051),
        new TargetItem("minecraft:paper", 10052),
        new TargetItem("minecraft:paper", 10053),
        new TargetItem("minecraft:paper", 10054),
        new TargetItem("minecraft:paper", 10055),
        new TargetItem("minecraft:paper", 10056),
        new TargetItem("minecraft:paper", 10057),
        new TargetItem("minecraft:paper", 10058),
        new TargetItem("minecraft:paper", 10059),
        new TargetItem("minecraft:paper", 10060),
        new TargetItem("minecraft:paper", 10061),
        new TargetItem("minecraft:paper", 10062),
        new TargetItem("minecraft:paper", 10063),
        new TargetItem("minecraft:paper", 10064),
        new TargetItem("minecraft:paper", 10065),
        new TargetItem("minecraft:paper", 10066),
        new TargetItem("minecraft:paper", 10067),
        new TargetItem("minecraft:paper", 10068),
        new TargetItem("minecraft:paper", 10069),
        new TargetItem("minecraft:paper", 10070),
        new TargetItem("minecraft:paper", 10071),
        new TargetItem("minecraft:paper", 10072),
        new TargetItem("minecraft:paper", 10073),
        new TargetItem("minecraft:paper", 10074),
        new TargetItem("minecraft:paper", 10143),
        new TargetItem("minecraft:paper", 10144),
        new TargetItem("minecraft:paper", 10145),
        new TargetItem("minecraft:paper", 10146),
        new TargetItem("minecraft:paper", 10147),
        new TargetItem("minecraft:paper", 10148),
        new TargetItem("minecraft:paper", 10149),
        new TargetItem("minecraft:paper", 10150),
        new TargetItem("minecraft:paper", 10151),
        new TargetItem("minecraft:paper", 10152),
        new TargetItem("minecraft:paper", 10153),
        new TargetItem("minecraft:paper", 10154),
        new TargetItem("minecraft:paper", 10155),
        new TargetItem("minecraft:paper", 10156),
        new TargetItem("minecraft:paper", 10157),
        new TargetItem("minecraft:paper", 10158),
        new TargetItem("minecraft:paper", 10159),
        new TargetItem("minecraft:paper", 10160),
        new TargetItem("minecraft:paper", 10161),
        new TargetItem("minecraft:paper", 10162),
        new TargetItem("minecraft:paper", 10163),
        new TargetItem("minecraft:paper", 10164),
        new TargetItem("minecraft:paper", 10165),
        new TargetItem("minecraft:paper", 10166),
        new TargetItem("minecraft:paper", 10167),
        new TargetItem("minecraft:paper", 10168),
        new TargetItem("minecraft:paper", 10169),
        new TargetItem("minecraft:paper", 10170),
        new TargetItem("minecraft:paper", 10171),
        new TargetItem("minecraft:paper", 10172),
        new TargetItem("minecraft:paper", 10173),
        new TargetItem("minecraft:paper", 10174),
        new TargetItem("minecraft:paper", 10175),
        new TargetItem("minecraft:paper", 10176),
        new TargetItem("minecraft:paper", 10177),
        new TargetItem("minecraft:paper", 10178),
        new TargetItem("minecraft:paper", 10179),
        new TargetItem("minecraft:paper", 10180),
        new TargetItem("minecraft:paper", 10181),
        new TargetItem("minecraft:paper", 10182),
        new TargetItem("minecraft:paper", 10183),
        new TargetItem("minecraft:paper", 10184),
        new TargetItem("minecraft:paper", 10185),
        new TargetItem("minecraft:paper", 10186),
        new TargetItem("minecraft:paper", 10187),
        new TargetItem("minecraft:paper", 10188),
        new TargetItem("minecraft:paper", 10189),
        new TargetItem("minecraft:paper", 10190),
        new TargetItem("minecraft:paper", 10191),
        new TargetItem("minecraft:paper", 10192),
        new TargetItem("minecraft:paper", 10193),
        new TargetItem("minecraft:paper", 10194),
        new TargetItem("minecraft:paper", 10195),
        new TargetItem("minecraft:paper", 10196),
        new TargetItem("minecraft:paper", 10197),
        new TargetItem("minecraft:paper", 10198),
        new TargetItem("minecraft:paper", 10199),
        new TargetItem("minecraft:paper", 10200),
        new TargetItem("minecraft:paper", 10201),
        new TargetItem("minecraft:paper", 10202),
        new TargetItem("minecraft:paper", 10203),
        new TargetItem("minecraft:paper", 10204),
        new TargetItem("minecraft:paper", 10205),
        new TargetItem("minecraft:paper", 10206),
        new TargetItem("minecraft:paper", 10207),
        new TargetItem("minecraft:paper", 10208),
        new TargetItem("minecraft:paper", 10209),
        new TargetItem("minecraft:paper", 10210),
        new TargetItem("minecraft:paper", 10211),
        new TargetItem("minecraft:paper", 10212),
        new TargetItem("minecraft:paper", 10213),
        new TargetItem("minecraft:paper", 10214),
        new TargetItem("minecraft:paper", 10215),
        new TargetItem("minecraft:paper", 10216),
        new TargetItem("minecraft:paper", 10217),
        new TargetItem("minecraft:paper", 10218),
        new TargetItem("minecraft:paper", 10219),
        new TargetItem("minecraft:paper", 10220),
        new TargetItem("minecraft:paper", 10221),
        new TargetItem("minecraft:paper", 10222),
        new TargetItem("minecraft:paper", 10223),
        new TargetItem("minecraft:paper", 10224),
        new TargetItem("minecraft:paper", 10225),
        new TargetItem("minecraft:paper", 10226),
        new TargetItem("minecraft:paper", 10227),
        new TargetItem("minecraft:paper", 10228),
        new TargetItem("minecraft:paper", 10229),
        new TargetItem("minecraft:paper", 10230),
        new TargetItem("minecraft:paper", 10231),
        new TargetItem("minecraft:paper", 10232),
        new TargetItem("minecraft:paper", 10233),
        new TargetItem("minecraft:paper", 10234),
        new TargetItem("minecraft:paper", 10235),
        new TargetItem("minecraft:paper", 10236),
        new TargetItem("minecraft:paper", 10237),
        new TargetItem("minecraft:paper", 10238),
        new TargetItem("minecraft:paper", 10239),
        new TargetItem("minecraft:paper", 10240),
        new TargetItem("minecraft:paper", 10241),
        new TargetItem("minecraft:paper", 10242),
        new TargetItem("minecraft:paper", 10243),
        new TargetItem("minecraft:paper", 10244),
        new TargetItem("minecraft:paper", 10245),
        new TargetItem("minecraft:paper", 10246),
        new TargetItem("minecraft:paper", 10247),
        new TargetItem("minecraft:paper", 10248),
        new TargetItem("minecraft:paper", 10249),
        new TargetItem("minecraft:paper", 10250),
        new TargetItem("minecraft:paper", 10251),
        new TargetItem("minecraft:paper", 10252),
        new TargetItem("minecraft:paper", 10253),
        new TargetItem("minecraft:paper", 10254),
        new TargetItem("minecraft:paper", 10255),
        new TargetItem("minecraft:paper", 10256),
        new TargetItem("minecraft:paper", 10257),
        new TargetItem("minecraft:paper", 10258),
        new TargetItem("minecraft:paper", 10259),
        new TargetItem("minecraft:paper", 10260),
        new TargetItem("minecraft:paper", 10261),
        new TargetItem("minecraft:paper", 10262),
        new TargetItem("minecraft:paper", 10263),
        new TargetItem("minecraft:paper", 10264),
        new TargetItem("minecraft:paper", 10265),
        new TargetItem("minecraft:paper", 10266),
        new TargetItem("minecraft:paper", 10267),
        new TargetItem("minecraft:paper", 10268),
        new TargetItem("minecraft:paper", 10269),
        new TargetItem("minecraft:paper", 10270),
        new TargetItem("minecraft:paper", 10271),
        new TargetItem("minecraft:paper", 10272),
        new TargetItem("minecraft:paper", 10273),
        new TargetItem("minecraft:paper", 10274),
        new TargetItem("minecraft:paper", 10275),
        new TargetItem("minecraft:paper", 10276),
        new TargetItem("minecraft:paper", 10277),
        new TargetItem("minecraft:paper", 10278),
        new TargetItem("minecraft:paper", 10279),
        new TargetItem("minecraft:paper", 10280),
        new TargetItem("minecraft:paper", 10281),
        new TargetItem("minecraft:paper", 10282),
        new TargetItem("minecraft:paper", 10283),
        new TargetItem("minecraft:paper", 10284),
        new TargetItem("minecraft:paper", 10285),
        new TargetItem("minecraft:paper", 10286),
        new TargetItem("minecraft:paper", 10287),
        new TargetItem("minecraft:paper", 10288),
        new TargetItem("minecraft:paper", 10289),
        new TargetItem("minecraft:paper", 10290),
        new TargetItem("minecraft:paper", 10291),
        new TargetItem("minecraft:paper", 10292),
        new TargetItem("minecraft:paper", 10293),
        new TargetItem("minecraft:paper", 10294),
        new TargetItem("minecraft:paper", 10295),
        new TargetItem("minecraft:paper", 10296),
        new TargetItem("minecraft:paper", 10297),
        new TargetItem("minecraft:paper", 10298),
        new TargetItem("minecraft:paper", 10299),
        new TargetItem("minecraft:paper", 10300),
        new TargetItem("minecraft:paper", 10301),
        new TargetItem("minecraft:paper", 10302),
        new TargetItem("minecraft:paper", 10303),
        new TargetItem("minecraft:paper", 10304),
        new TargetItem("minecraft:paper", 10305),
        new TargetItem("minecraft:paper", 10306),
        new TargetItem("minecraft:paper", 10307),
        new TargetItem("minecraft:paper", 10308),
        new TargetItem("minecraft:paper", 10309),
        new TargetItem("minecraft:paper", 10310),
        new TargetItem("minecraft:paper", 10311),
        new TargetItem("minecraft:paper", 10312),
        new TargetItem("minecraft:paper", 10313),
        new TargetItem("minecraft:paper", 10314),
        new TargetItem("minecraft:paper", 10315),
        new TargetItem("minecraft:paper", 10316),
        new TargetItem("minecraft:paper", 10317),
        new TargetItem("minecraft:paper", 10318),
        new TargetItem("minecraft:paper", 10319),
        new TargetItem("minecraft:paper", 10320),
        new TargetItem("minecraft:paper", 10321),
        new TargetItem("minecraft:paper", 10322),
        new TargetItem("minecraft:paper", 10323),
        new TargetItem("minecraft:paper", 10324),
        new TargetItem("minecraft:paper", 10325),
        new TargetItem("minecraft:paper", 10326),
        new TargetItem("minecraft:paper", 10327),
        new TargetItem("minecraft:paper", 10328),
        new TargetItem("minecraft:paper", 10329),
        new TargetItem("minecraft:paper", 10330),
        new TargetItem("minecraft:paper", 10331),
        new TargetItem("minecraft:paper", 10332),
        new TargetItem("minecraft:paper", 10333),
        new TargetItem("minecraft:paper", 10334),
        new TargetItem("minecraft:paper", 10335),
        new TargetItem("minecraft:paper", 10336),
        new TargetItem("minecraft:paper", 10337),
        new TargetItem("minecraft:paper", 10338),
        new TargetItem("minecraft:paper", 10339),
        new TargetItem("minecraft:paper", 10340),
        new TargetItem("minecraft:paper", 10341),
        new TargetItem("minecraft:paper", 10342),
        new TargetItem("minecraft:paper", 10343),
        new TargetItem("minecraft:paper", 10344),
        new TargetItem("minecraft:paper", 10345),
        new TargetItem("minecraft:paper", 10346),
        new TargetItem("minecraft:paper", 10347),
        new TargetItem("minecraft:paper", 10348),
        new TargetItem("minecraft:paper", 10349),
        new TargetItem("minecraft:paper", 10350),
        new TargetItem("minecraft:paper", 10351),
        new TargetItem("minecraft:paper", 10352),
        new TargetItem("minecraft:paper", 10353),
        new TargetItem("minecraft:paper", 10354),
        new TargetItem("minecraft:paper", 10355),
        new TargetItem("minecraft:paper", 10356),
        new TargetItem("minecraft:paper", 10357),
        new TargetItem("minecraft:paper", 10358),
        new TargetItem("minecraft:paper", 10359),
        new TargetItem("minecraft:paper", 10360),
        new TargetItem("minecraft:paper", 10361),
        new TargetItem("minecraft:paper", 10362),
        new TargetItem("minecraft:paper", 10363),
        new TargetItem("minecraft:paper", 10364),
        new TargetItem("minecraft:paper", 10365),
        new TargetItem("minecraft:paper", 10366),
        new TargetItem("minecraft:paper", 10367),
        new TargetItem("minecraft:paper", 10368),
        new TargetItem("minecraft:paper", 10369),
        new TargetItem("minecraft:paper", 10370),
        new TargetItem("minecraft:paper", 10371),
        new TargetItem("minecraft:paper", 10372),
        new TargetItem("minecraft:paper", 10373),
        new TargetItem("minecraft:paper", 10374),
        new TargetItem("minecraft:paper", 10375),
        new TargetItem("minecraft:paper", 10376),
        new TargetItem("minecraft:paper", 10377),
        new TargetItem("minecraft:paper", 10378),
        new TargetItem("minecraft:paper", 10379),
        new TargetItem("minecraft:paper", 10380),
        new TargetItem("minecraft:paper", 10381),
        new TargetItem("minecraft:paper", 10382),
        new TargetItem("minecraft:paper", 10383),
        new TargetItem("minecraft:paper", 10384),
        new TargetItem("minecraft:paper", 10385),
        new TargetItem("minecraft:paper", 10386),
        new TargetItem("minecraft:paper", 10387),
        new TargetItem("minecraft:paper", 10388),
        new TargetItem("minecraft:paper", 10389),
        new TargetItem("minecraft:paper", 10390),
        new TargetItem("minecraft:paper", 10391),
        new TargetItem("minecraft:paper", 10392),
        new TargetItem("minecraft:paper", 10393),
        new TargetItem("minecraft:paper", 10394),
        new TargetItem("minecraft:paper", 10395),
        new TargetItem("minecraft:paper", 10396),
        new TargetItem("minecraft:paper", 10397),
        new TargetItem("minecraft:paper", 10398),
        new TargetItem("minecraft:paper", 10399),
        new TargetItem("minecraft:paper", 10400),
        new TargetItem("minecraft:paper", 10401),
        new TargetItem("minecraft:paper", 10402),
        new TargetItem("minecraft:paper", 10403),
        new TargetItem("minecraft:paper", 10404),
        new TargetItem("minecraft:paper", 10405),
        new TargetItem("minecraft:paper", 10406),
        new TargetItem("minecraft:paper", 10407),
        new TargetItem("minecraft:paper", 10408),
        new TargetItem("minecraft:paper", 10409),
        new TargetItem("minecraft:paper", 10410),
        new TargetItem("minecraft:paper", 10411),
        new TargetItem("minecraft:paper", 10412),
        new TargetItem("minecraft:paper", 10413),
        new TargetItem("minecraft:paper", 10414),
        new TargetItem("minecraft:paper", 10415),
        new TargetItem("minecraft:paper", 10416),
        new TargetItem("minecraft:paper", 10417),
        new TargetItem("minecraft:paper", 10418),
        new TargetItem("minecraft:paper", 10419),
        new TargetItem("minecraft:paper", 10420),
        new TargetItem("minecraft:paper", 10421),
        new TargetItem("minecraft:paper", 10422),
        new TargetItem("minecraft:paper", 10423),
        new TargetItem("minecraft:paper", 10424),
        new TargetItem("minecraft:paper", 10425),
        new TargetItem("minecraft:paper", 10426),
        new TargetItem("minecraft:paper", 10427),
        new TargetItem("minecraft:paper", 10428),
        new TargetItem("minecraft:paper", 10429),
        new TargetItem("minecraft:paper", 10430),
        new TargetItem("minecraft:paper", 10431),
        new TargetItem("minecraft:paper", 10432),
        new TargetItem("minecraft:paper", 10433),
        new TargetItem("minecraft:paper", 10434),
        new TargetItem("minecraft:paper", 10435),
        new TargetItem("minecraft:paper", 10436),
        new TargetItem("minecraft:paper", 10437),
        new TargetItem("minecraft:paper", 10438),
        new TargetItem("minecraft:paper", 10439),
        new TargetItem("minecraft:paper", 10440),
        new TargetItem("minecraft:paper", 10441),
        new TargetItem("minecraft:paper", 10442),
        new TargetItem("minecraft:paper", 10443),
        new TargetItem("minecraft:paper", 10444),
        new TargetItem("minecraft:paper", 10445),
        new TargetItem("minecraft:paper", 10446),
        new TargetItem("minecraft:paper", 10447),
        new TargetItem("minecraft:paper", 10448),
        new TargetItem("minecraft:paper", 10449),
        new TargetItem("minecraft:paper", 10450),
        new TargetItem("minecraft:paper", 10471),
        new TargetItem("minecraft:paper", 10472),
        new TargetItem("minecraft:paper", 10473),
        new TargetItem("minecraft:paper", 10474),
        new TargetItem("minecraft:paper", 10475),
        new TargetItem("minecraft:paper", 10476),
        new TargetItem("minecraft:paper", 10477),
        new TargetItem("minecraft:paper", 10478),
        new TargetItem("minecraft:paper", 10479),
        new TargetItem("minecraft:paper", 10480),
        new TargetItem("minecraft:paper", 10481),
        new TargetItem("minecraft:paper", 10482),
        new TargetItem("minecraft:paper", 10483),
        new TargetItem("minecraft:paper", 10484),
        new TargetItem("minecraft:paper", 10485),
        new TargetItem("minecraft:paper", 10486),
        new TargetItem("minecraft:paper", 10487),
        new TargetItem("minecraft:paper", 10488),
        new TargetItem("minecraft:paper", 10489),
        new TargetItem("minecraft:paper", 10491),
        new TargetItem("minecraft:paper", 10492),
        new TargetItem("minecraft:paper", 10494),
        new TargetItem("minecraft:paper", 10495),
        new TargetItem("minecraft:paper", 10496),
        new TargetItem("minecraft:paper", 10497),
        new TargetItem("minecraft:paper", 10498),
        new TargetItem("minecraft:paper", 10499),
        new TargetItem("minecraft:paper", 10500),
        new TargetItem("minecraft:paper", 10501),
        new TargetItem("minecraft:paper", 10502),
        new TargetItem("minecraft:paper", 10503),
        new TargetItem("minecraft:paper", 10504),
        new TargetItem("minecraft:paper", 10505),
        new TargetItem("minecraft:paper", 10506),
        new TargetItem("minecraft:paper", 10507),
        new TargetItem("minecraft:paper", 10508),
        new TargetItem("minecraft:paper", 10509),
        new TargetItem("minecraft:paper", 10510),
        new TargetItem("minecraft:paper", 10515),
        new TargetItem("minecraft:paper", 10516),
        new TargetItem("minecraft:paper", 10517),
        new TargetItem("minecraft:paper", 10518),
        new TargetItem("minecraft:paper", 10519),
        new TargetItem("minecraft:paper", 10520),
        new TargetItem("minecraft:paper", 10521),
        new TargetItem("minecraft:paper", 10522),
        new TargetItem("minecraft:paper", 10523),
        new TargetItem("minecraft:paper", 10524),
        new TargetItem("minecraft:paper", 10525),
        new TargetItem("minecraft:paper", 10526),
        new TargetItem("minecraft:paper", 10527),
        new TargetItem("minecraft:paper", 10528),
        new TargetItem("minecraft:paper", 10529),
        new TargetItem("minecraft:paper", 10530),
        new TargetItem("minecraft:paper", 10531),
        new TargetItem("minecraft:paper", 10532),
        new TargetItem("minecraft:paper", 10533),
        new TargetItem("minecraft:paper", 10534),
        new TargetItem("minecraft:paper", 10535),
        new TargetItem("minecraft:paper", 10536),
        new TargetItem("minecraft:paper", 10537),
        new TargetItem("minecraft:paper", 10538),
        new TargetItem("minecraft:paper", 10539),
        new TargetItem("minecraft:paper", 10540),
        new TargetItem("minecraft:paper", 10549),
        new TargetItem("minecraft:paper", 10550),
        new TargetItem("minecraft:paper", 10551),
        new TargetItem("minecraft:paper", 10552),
        new TargetItem("minecraft:paper", 10553),
        new TargetItem("minecraft:paper", 10570),
        new TargetItem("minecraft:paper", 10571),
        new TargetItem("minecraft:paper", 10572),
        new TargetItem("minecraft:paper", 10573),
        new TargetItem("minecraft:paper", 10574),
        new TargetItem("minecraft:paper", 10575),
        new TargetItem("minecraft:paper", 10576),
        new TargetItem("minecraft:paper", 10577),
        new TargetItem("minecraft:paper", 10578),
        new TargetItem("minecraft:paper", 10579),
        new TargetItem("minecraft:paper", 10580),
        new TargetItem("minecraft:paper", 10581),
        new TargetItem("minecraft:paper", 10582),
        new TargetItem("minecraft:paper", 10583),
        new TargetItem("minecraft:paper", 10584),
        new TargetItem("minecraft:paper", 10585),
        new TargetItem("minecraft:paper", 10586),
        new TargetItem("minecraft:paper", 10587),
        new TargetItem("minecraft:paper", 10588),
        new TargetItem("minecraft:paper", 10589),
        new TargetItem("minecraft:paper", 10590),
        new TargetItem("minecraft:paper", 10591),
        new TargetItem("minecraft:paper", 10592),
        new TargetItem("minecraft:paper", 10593),
        new TargetItem("minecraft:paper", 10594),
        new TargetItem("minecraft:paper", 10595),
        new TargetItem("minecraft:paper", 10596),
        new TargetItem("minecraft:paper", 10597),
        new TargetItem("minecraft:paper", 10598),
        new TargetItem("minecraft:paper", 10599),
        new TargetItem("minecraft:paper", 10600),
        new TargetItem("minecraft:paper", 10601),
        new TargetItem("minecraft:paper", 10602),
        new TargetItem("minecraft:paper", 10603),
        new TargetItem("minecraft:paper", 10604),
        new TargetItem("minecraft:paper", 10605),
        new TargetItem("minecraft:paper", 10606),
        new TargetItem("minecraft:paper", 10607),
        new TargetItem("minecraft:paper", 10608),
        new TargetItem("minecraft:paper", 10609),
        new TargetItem("minecraft:paper", 10610),
        new TargetItem("minecraft:paper", 10611),
        new TargetItem("minecraft:paper", 10612),
        new TargetItem("minecraft:paper", 10613),
        new TargetItem("minecraft:paper", 10614),
        new TargetItem("minecraft:paper", 10615),
        new TargetItem("minecraft:paper", 10616),
        new TargetItem("minecraft:paper", 10617),
        new TargetItem("minecraft:paper", 10618),
        new TargetItem("minecraft:paper", 10619),
        new TargetItem("minecraft:paper", 10620),
        new TargetItem("minecraft:paper", 10621),
        new TargetItem("minecraft:paper", 10622),
        new TargetItem("minecraft:paper", 10623),
        new TargetItem("minecraft:paper", 10628),
        new TargetItem("minecraft:paper", 10629),
        new TargetItem("minecraft:paper", 10630),
        new TargetItem("minecraft:paper", 10631),
        new TargetItem("minecraft:paper", 10632),
        new TargetItem("minecraft:paper", 10633),
        new TargetItem("minecraft:paper", 10634),
        new TargetItem("minecraft:paper", 10635),
        new TargetItem("minecraft:paper", 10636),
        new TargetItem("minecraft:paper", 10637),
        new TargetItem("minecraft:paper", 10638),
        new TargetItem("minecraft:paper", 10639),
        new TargetItem("minecraft:paper", 10640),
        new TargetItem("minecraft:paper", 10641),
        new TargetItem("minecraft:paper", 10642),
        new TargetItem("minecraft:paper", 10643),
        new TargetItem("minecraft:paper", 10644),
        new TargetItem("minecraft:paper", 10645),
        new TargetItem("minecraft:paper", 10646),
        new TargetItem("minecraft:paper", 10647),
        new TargetItem("minecraft:paper", 10648),
        new TargetItem("minecraft:paper", 10649),
        new TargetItem("minecraft:paper", 10650),
        new TargetItem("minecraft:paper", 10651),
        new TargetItem("minecraft:paper", 10652),
        new TargetItem("minecraft:paper", 10653),
        new TargetItem("minecraft:paper", 10654),
        new TargetItem("minecraft:paper", 10655),
        new TargetItem("minecraft:paper", 10656),
        new TargetItem("minecraft:paper", 10657),
        new TargetItem("minecraft:paper", 10658),
        new TargetItem("minecraft:paper", 10659),
        new TargetItem("minecraft:paper", 10660),
        new TargetItem("minecraft:paper", 10661),
        new TargetItem("minecraft:paper", 10662),
        new TargetItem("minecraft:paper", 10663),
        new TargetItem("minecraft:paper", 10664),
        new TargetItem("minecraft:paper", 10665),
        new TargetItem("minecraft:paper", 10666),
        new TargetItem("minecraft:paper", 10667),
        new TargetItem("minecraft:paper", 10668),
        new TargetItem("minecraft:paper", 10669),
        new TargetItem("minecraft:paper", 10670),
        new TargetItem("minecraft:paper", 10671),
        new TargetItem("minecraft:paper", 10672),
        new TargetItem("minecraft:paper", 10673),
        new TargetItem("minecraft:paper", 10674),
        new TargetItem("minecraft:paper", 10675),
        new TargetItem("minecraft:paper", 10676),
        new TargetItem("minecraft:paper", 10677),
        new TargetItem("minecraft:paper", 10678),
        new TargetItem("minecraft:paper", 10679),
        new TargetItem("minecraft:paper", 10680),
        new TargetItem("minecraft:paper", 10681),
        new TargetItem("minecraft:paper", 49998),
        new TargetItem("minecraft:paper", 49999),
        new TargetItem("minecraft:paper", 50001),
        new TargetItem("minecraft:paper", 50002),
        new TargetItem("minecraft:paper", 50003),
        new TargetItem("minecraft:paper", 50004)
        // Add more items here:
        // new TargetItem("minecraft:stick", 99999),
        // new TargetItem("minecraft:diamond", null)  // matches any diamond with any CMD
    );
    
    // Helper class for target items
    private static class TargetItem {
        final String itemId;
        final Integer customModelData; // null = match any CMD, 0 = match no CMD
        
        TargetItem(String itemId, Integer customModelData) {
            this.itemId = itemId;
            this.customModelData = customModelData;
        }
        
        @Override
        public String toString() {
            return customModelData != null 
                ? String.format("%s (CMD: %d)", itemId, customModelData)
                : String.format("%s (any CMD)", itemId);
        }
    }
    
    // Number of threads for parallel processing
    private static final int THREAD_COUNT = Runtime.getRuntime().availableProcessors();
    
    private static final Set<String> CONTAINER_TYPES = Set.of(
        "minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel",
        "minecraft:shulker_box", "minecraft:white_shulker_box", "minecraft:orange_shulker_box",
        "minecraft:magenta_shulker_box", "minecraft:light_blue_shulker_box", "minecraft:yellow_shulker_box",
        "minecraft:lime_shulker_box", "minecraft:pink_shulker_box", "minecraft:gray_shulker_box",
        "minecraft:light_gray_shulker_box", "minecraft:cyan_shulker_box", "minecraft:purple_shulker_box",
        "minecraft:blue_shulker_box", "minecraft:brown_shulker_box", "minecraft:green_shulker_box",
        "minecraft:red_shulker_box", "minecraft:black_shulker_box",
        "minecraft:dispenser", "minecraft:dropper", "minecraft:hopper"
    );
    
    private static final Set<String> SHULKER_BOX_IDS = Set.of(
        "minecraft:shulker_box", "minecraft:white_shulker_box", "minecraft:orange_shulker_box",
        "minecraft:magenta_shulker_box", "minecraft:light_blue_shulker_box", "minecraft:yellow_shulker_box",
        "minecraft:lime_shulker_box", "minecraft:pink_shulker_box", "minecraft:gray_shulker_box",
        "minecraft:light_gray_shulker_box", "minecraft:cyan_shulker_box", "minecraft:purple_shulker_box",
        "minecraft:blue_shulker_box", "minecraft:brown_shulker_box", "minecraft:green_shulker_box",
        "minecraft:red_shulker_box", "minecraft:black_shulker_box"
    );
    
    // Statistics
    private static final AtomicInteger filesProcessed = new AtomicInteger(0);
    private static final AtomicInteger itemsRemoved = new AtomicInteger(0);
    private static final AtomicInteger debugItemsPrinted = new AtomicInteger(0);
    private static final List<String> removalLog = Collections.synchronizedList(new ArrayList<>());
    
    // =============================================================================
    // MAIN
    // =============================================================================
    
    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("MINECRAFT ITEM REMOVAL TOOL (Java)");
        System.out.println("=".repeat(60));
        System.out.printf("World Path: %s%n", WORLD_PATH);
        System.out.println("Target Items:");
        for (TargetItem item : TARGET_ITEMS) {
            System.out.printf("  - %s%n", item);
        }
        System.out.printf("DRY RUN: %s%n", DRY_RUN);
        System.out.printf("Threads: %d%n", THREAD_COUNT);
        System.out.println("=".repeat(60));
        System.out.println();
        
        Path worldPath = Paths.get(WORLD_PATH);
        if (!Files.exists(worldPath)) {
            System.err.println("[ERROR] World path does not exist: " + worldPath);
            return;
        }
        
        long startTime = System.currentTimeMillis();
        
        // Process region files (block entities)
        System.out.println("[INFO] Processing region files (block entities)...");
        int regionRemoved = processAllRegions(worldPath);
        System.out.printf("[INFO] Removed %d items from block entities%n%n", regionRemoved);
        
        // Process player data
        System.out.println("[INFO] Processing player data files...");
        int playerRemoved = processAllPlayers(worldPath);
        System.out.printf("[INFO] Removed %d items from player data%n%n", playerRemoved);
        
        long elapsed = System.currentTimeMillis() - startTime;
        
        // Summary
        System.out.println("=".repeat(60));
        System.out.println("SUMMARY");
        System.out.println("=".repeat(60));
        System.out.printf("Files processed: %d%n", filesProcessed.get());
        System.out.printf("Items removed: %d%n", itemsRemoved.get());
        System.out.printf("Time elapsed: %.2f seconds%n", elapsed / 1000.0);
        if (DRY_RUN) {
            System.out.println("\n*** DRY RUN - No changes were saved ***");
        }
        System.out.println("=".repeat(60));
        
        // Print removal log
        if (!removalLog.isEmpty()) {
            System.out.println("\nRemoval Log:");
            removalLog.forEach(System.out::println);
        }
    }
    
    // =============================================================================
    // ITEM PROCESSING
    // =============================================================================
    
    private static String getItemId(CompoundTag item) {
        if (item == null) return null;
        StringTag idTag = item.getStringTag("id");
        return idTag != null ? idTag.getValue() : null;
    }
    
    private static Integer getCustomModelData(CompoundTag item) {
        if (item == null) return null;
        
        // Modern format (1.20.5+): components."minecraft:custom_model_data"
        CompoundTag components = item.getCompoundTag("components");
        if (components != null) {
            Tag<?> cmdTag = components.get("minecraft:custom_model_data");
            
            // MC 1.21+ format: CompoundTag with "floats" list
            if (cmdTag instanceof CompoundTag) {
                CompoundTag cmdCompound = (CompoundTag) cmdTag;
                ListTag<?> floatsList = cmdCompound.getListTag("floats");
                if (floatsList != null && floatsList.size() > 0) {
                    Tag<?> firstFloat = floatsList.get(0);
                    if (firstFloat instanceof FloatTag) {
                        return (int) ((FloatTag) firstFloat).asFloat();
                    }
                }
            }
            
            // MC 1.20.5-1.20.6 format: direct IntTag
            if (cmdTag instanceof IntTag) {
                return ((IntTag) cmdTag).asInt();
            }
        }
        
        // Legacy format (pre-1.20.5): tag.CustomModelData
        CompoundTag tag = item.getCompoundTag("tag");
        if (tag != null) {
            IntTag cmdTag = tag.getIntTag("CustomModelData");
            if (cmdTag != null) {
                return cmdTag.asInt();
            }
        }
        
        return null;
    }
    
    private static boolean isTargetItem(CompoundTag item) {
        String id = getItemId(item);
        if (id == null) return false;
        
        Integer cmd = getCustomModelData(item);
        
        for (TargetItem target : TARGET_ITEMS) {
            if (target.itemId.equals(id)) {
                if (target.customModelData == null) {
                    // Match any item with this ID (any CMD or no CMD)
                    return true;
                } else if (target.customModelData == 0) {
                    // Match only items WITHOUT CustomModelData
                    if (cmd == null) return true;
                } else {
                    // Match items with specific CustomModelData
                    if (cmd != null && cmd.equals(target.customModelData)) return true;
                }
            }
        }
        return false;
    }
    
    private static boolean isShulkerBox(CompoundTag item) {
        String id = getItemId(item);
        return id != null && SHULKER_BOX_IDS.contains(id);
    }
    
    private static ListTag<CompoundTag> getShulkerItems(CompoundTag item) {
        if (item == null) return null;
        
        // Modern format (1.20.5+): components."minecraft:container"
        CompoundTag components = item.getCompoundTag("components");
        if (components != null) {
            @SuppressWarnings("unchecked")
            ListTag<CompoundTag> container = (ListTag<CompoundTag>) components.getListTag("minecraft:container");
            if (container != null) return container;
        }
        
        // Legacy format: tag.BlockEntityTag.Items
        CompoundTag tag = item.getCompoundTag("tag");
        if (tag != null) {
            CompoundTag blockEntityTag = tag.getCompoundTag("BlockEntityTag");
            if (blockEntityTag != null) {
                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> items = (ListTag<CompoundTag>) blockEntityTag.getListTag("Items");
                return items;
            }
        }
        
        return null;
    }
    
    /**
     * Recursively process an item list, removing target items.
     * Also checks inside shulker boxes for nested items.
     */
    private static int processItems(ListTag<CompoundTag> itemList, String context) {
        if (itemList == null || itemList.size() == 0) return 0;
        
        int removedCount = 0;
        List<Integer> indicesToRemove = new ArrayList<>();
        
        // First pass: identify items to remove and process nested shulkers
        for (int i = 0; i < itemList.size(); i++) {
            CompoundTag item = itemList.get(i);
            if (item == null) continue;
            
            // Check for nested shulker box items
            if (isShulkerBox(item)) {
                ListTag<CompoundTag> nestedItems = getShulkerItems(item);
                if (nestedItems != null) {
                    String nestedContext = context + " -> Shulker Box (slot " + i + ")";
                    removedCount += processItems(nestedItems, nestedContext);
                }
            }
            
            // Check if this item should be removed
            if (isTargetItem(item)) {
                indicesToRemove.add(i);
                String id = getItemId(item);
                Integer cmd = getCustomModelData(item);
                String msg = String.format("[REMOVAL] %s | Slot %d | %s (CMD: %d)", context, i, id, cmd);
                removalLog.add(msg);
                System.out.println(msg);
            }
        }
        
        // Second pass: remove items (in reverse order to preserve indices)
        Collections.reverse(indicesToRemove);
        for (int idx : indicesToRemove) {
            itemList.remove(idx);
            removedCount++;
            itemsRemoved.incrementAndGet();
        }
        
        return removedCount;
    }
    
    // =============================================================================
    // REGION FILE PROCESSING (Direct MCA manipulation for MC 1.18+)
    // =============================================================================
    
    private static final int SECTOR_SIZE = 4096;
    
    /**
     * Process a region file by directly manipulating the MCA format.
     * This bypasses the Querz library's chunk handling which doesn't support 1.18+ format properly.
     */
    private static int processRegionFile(File regionFile) {
        int totalRemoved = 0;
        
        try {
            // Read entire file
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return 0; // Need at least header (4096 locations + 4096 timestamps)
            
            // Track which chunks were modified and their new data
            Map<Integer, byte[]> modifiedChunks = new HashMap<>();
            
            // Process each chunk (32x32 = 1024 chunks per region)
            for (int chunkIndex = 0; chunkIndex < 1024; chunkIndex++) {
                // Read location from header (4 bytes per chunk)
                int headerOffset = chunkIndex * 4;
                int locationData = ((fileData[headerOffset] & 0xFF) << 16) |
                                   ((fileData[headerOffset + 1] & 0xFF) << 8) |
                                   (fileData[headerOffset + 2] & 0xFF);
                int sectorCount = fileData[headerOffset + 3] & 0xFF;
                
                if (locationData == 0 || sectorCount == 0) continue; // Empty chunk
                
                int chunkOffset = locationData * SECTOR_SIZE;
                if (chunkOffset + 5 > fileData.length) continue; // Invalid offset
                
                // Read chunk header (5 bytes: 4 byte length + 1 byte compression type)
                int chunkLength = ((fileData[chunkOffset] & 0xFF) << 24) |
                                  ((fileData[chunkOffset + 1] & 0xFF) << 16) |
                                  ((fileData[chunkOffset + 2] & 0xFF) << 8) |
                                  (fileData[chunkOffset + 3] & 0xFF);
                int compressionType = fileData[chunkOffset + 4] & 0xFF;
                
                if (chunkLength <= 1 || chunkOffset + 4 + chunkLength > fileData.length) continue;
                
                // Only support zlib (type 2) compression
                if (compressionType != 2) {
                    System.err.printf("[WARN] Unsupported compression type %d in %s chunk %d%n", 
                        compressionType, regionFile.getName(), chunkIndex);
                    continue;
                }
                
                // Decompress chunk NBT data
                byte[] compressedData = Arrays.copyOfRange(fileData, chunkOffset + 5, chunkOffset + 4 + chunkLength);
                CompoundTag chunkData;
                try (ByteArrayInputStream bais = new ByteArrayInputStream(compressedData);
                     InflaterInputStream inflater = new InflaterInputStream(bais);
                     NBTInputStream nbtIn = new NBTInputStream(inflater)) {
                    NamedTag namedTag = nbtIn.readTag(Tag.DEFAULT_MAX_DEPTH);
                    if (!(namedTag.getTag() instanceof CompoundTag)) continue;
                    chunkData = (CompoundTag) namedTag.getTag();
                } catch (Exception e) {
                    continue; // Skip corrupted chunks
                }
                
                // Find block entities
                ListTag<CompoundTag> blockEntities = null;
                
                // Modern format (1.18+): block_entities at root level
                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> modernBE = (ListTag<CompoundTag>) chunkData.getListTag("block_entities");
                if (modernBE != null) {
                    blockEntities = modernBE;
                }
                
                // Legacy format (pre-1.18): Level.TileEntities
                if (blockEntities == null) {
                    CompoundTag level = chunkData.getCompoundTag("Level");
                    if (level != null) {
                        @SuppressWarnings("unchecked")
                        ListTag<CompoundTag> legacyBE = (ListTag<CompoundTag>) level.getListTag("TileEntities");
                        blockEntities = legacyBE;
                    }
                }
                
                if (blockEntities == null || blockEntities.size() == 0) continue;
                
                boolean chunkModified = false;
                
                for (CompoundTag blockEntity : blockEntities) {
                    String beId = null;
                    StringTag idTag = blockEntity.getStringTag("id");
                    if (idTag != null) beId = idTag.getValue();
                    
                    if (beId == null || !CONTAINER_TYPES.contains(beId)) continue;
                    
                    int x = blockEntity.getInt("x");
                    int y = blockEntity.getInt("y");
                    int z = blockEntity.getInt("z");
                    
                    @SuppressWarnings("unchecked")
                    ListTag<CompoundTag> items = (ListTag<CompoundTag>) blockEntity.getListTag("Items");
                    if (items == null || items.size() == 0) continue;
                    
                    // Debug: print first few items to understand the format
                    if (DEBUG_MODE && debugItemsPrinted.get() < 50) {
                        for (int ii = 0; ii < items.size(); ii++) {
                            CompoundTag item = items.get(ii);
                            String itemId = getItemId(item);
                            // Print all flint items or items with components
                            if ("minecraft:flint".equals(itemId) || item.containsKey("components")) {
                                System.out.printf("[DEBUG] Found %s @ (%d, %d, %d): %s%n", 
                                    itemId, x, y, z, item.toString());
                                debugItemsPrinted.incrementAndGet();
                            }
                        }
                    }
                    
                    String context = String.format("%s | Chunk %d | %s @ (%d, %d, %d)", 
                        regionFile.getName(), chunkIndex, beId, x, y, z);
                    
                    int removed = processItems(items, context);
                    if (removed > 0) {
                        totalRemoved += removed;
                        chunkModified = true;
                    }
                }
                
                // If chunk was modified, serialize it back
                if (chunkModified && !DRY_RUN) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    try (DeflaterOutputStream deflater = new DeflaterOutputStream(baos);
                         NBTOutputStream nbtOut = new NBTOutputStream(deflater)) {
                        nbtOut.writeTag(new NamedTag("", chunkData), Tag.DEFAULT_MAX_DEPTH);
                    }
                    modifiedChunks.put(chunkIndex, baos.toByteArray());
                }
            }
            
            // Write modified chunks back to file
            if (!modifiedChunks.isEmpty() && !DRY_RUN) {
                writeModifiedRegion(regionFile, fileData, modifiedChunks);
                System.out.printf("[INFO] Saved %d modified chunks to %s%n", 
                    modifiedChunks.size(), regionFile.getName());
            }
            
        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }
        
        return totalRemoved;
    }
    
    /**
     * Write modified chunks back to the region file.
     * This rebuilds the file with proper sector alignment.
     */
    private static void writeModifiedRegion(File regionFile, byte[] originalData, 
                                            Map<Integer, byte[]> modifiedChunks) throws IOException {
        // Parse original chunk locations
        int[][] chunkInfo = new int[1024][3]; // [offset, sectorCount, compressionType]
        
        for (int i = 0; i < 1024; i++) {
            int headerOffset = i * 4;
            int locationData = ((originalData[headerOffset] & 0xFF) << 16) |
                               ((originalData[headerOffset + 1] & 0xFF) << 8) |
                               (originalData[headerOffset + 2] & 0xFF);
            int sectorCount = originalData[headerOffset + 3] & 0xFF;
            chunkInfo[i][0] = locationData;
            chunkInfo[i][1] = sectorCount;
            chunkInfo[i][2] = 2; // zlib compression
        }
        
        // Build new file
        ByteArrayOutputStream newFile = new ByteArrayOutputStream();
        
        // Reserve space for headers (8192 bytes = 4096 locations + 4096 timestamps)
        byte[] newLocationHeader = new byte[4096];
        byte[] newTimestampHeader = Arrays.copyOfRange(originalData, 4096, 8192);
        newFile.write(newLocationHeader);
        newFile.write(newTimestampHeader);
        
        int currentSector = 2; // Start after headers (sector 0 and 1)
        
        for (int i = 0; i < 1024; i++) {
            byte[] chunkData;
            
            if (modifiedChunks.containsKey(i)) {
                // Use modified chunk data
                chunkData = modifiedChunks.get(i);
            } else if (chunkInfo[i][0] != 0 && chunkInfo[i][1] != 0) {
                // Copy original chunk data
                int origOffset = chunkInfo[i][0] * SECTOR_SIZE;
                int chunkLength = ((originalData[origOffset] & 0xFF) << 24) |
                                  ((originalData[origOffset + 1] & 0xFF) << 16) |
                                  ((originalData[origOffset + 2] & 0xFF) << 8) |
                                  (originalData[origOffset + 3] & 0xFF);
                if (origOffset + 4 + chunkLength <= originalData.length) {
                    chunkData = Arrays.copyOfRange(originalData, origOffset + 5, origOffset + 4 + chunkLength);
                } else {
                    continue; // Skip invalid chunk
                }
            } else {
                continue; // Empty chunk
            }
            
            // Calculate sectors needed (chunk header is 5 bytes: 4 length + 1 compression)
            int totalSize = 5 + chunkData.length;
            int sectorsNeeded = (totalSize + SECTOR_SIZE - 1) / SECTOR_SIZE;
            
            // Write chunk header + data
            byte[] chunkHeader = new byte[5];
            int dataLength = chunkData.length + 1; // +1 for compression type byte
            chunkHeader[0] = (byte) ((dataLength >> 24) & 0xFF);
            chunkHeader[1] = (byte) ((dataLength >> 16) & 0xFF);
            chunkHeader[2] = (byte) ((dataLength >> 8) & 0xFF);
            chunkHeader[3] = (byte) (dataLength & 0xFF);
            chunkHeader[4] = 2; // zlib compression
            
            // Pad current position to sector boundary if needed
            int currentPos = newFile.size();
            int expectedPos = currentSector * SECTOR_SIZE;
            if (currentPos < expectedPos) {
                newFile.write(new byte[expectedPos - currentPos]);
            }
            
            newFile.write(chunkHeader);
            newFile.write(chunkData);
            
            // Pad to sector boundary
            int written = 5 + chunkData.length;
            int padding = (sectorsNeeded * SECTOR_SIZE) - written;
            if (padding > 0) {
                newFile.write(new byte[padding]);
            }
            
            // Update location header
            int headerOffset = i * 4;
            newLocationHeader[headerOffset] = (byte) ((currentSector >> 16) & 0xFF);
            newLocationHeader[headerOffset + 1] = (byte) ((currentSector >> 8) & 0xFF);
            newLocationHeader[headerOffset + 2] = (byte) (currentSector & 0xFF);
            newLocationHeader[headerOffset + 3] = (byte) sectorsNeeded;
            
            currentSector += sectorsNeeded;
        }
        
        // Write the complete file
        byte[] finalData = newFile.toByteArray();
        // Copy location header into final data
        System.arraycopy(newLocationHeader, 0, finalData, 0, 4096);
        
        Files.write(regionFile.toPath(), finalData);
    }
    
    private static int processAllRegions(Path worldPath) {
        Path regionDir = worldPath.resolve("region");
        if (!Files.exists(regionDir)) {
            System.err.println("[ERROR] Region directory not found: " + regionDir);
            return 0;
        }
        
        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(regionDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list region files: " + e.getMessage());
            return 0;
        }
        
        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d region files to process%n", totalFiles);
        
        AtomicInteger totalRemoved = new AtomicInteger(0);
        AtomicInteger processed = new AtomicInteger(0);
        
        // Use parallel processing with thread pool
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Integer>> futures = new ArrayList<>();
        
        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                int removed = processRegionFile(mcaFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                printProgress("Regions", current, totalFiles, mcaFile.getName());
                return removed;
            }));
        }
        
        // Wait for all tasks to complete
        for (Future<Integer> future : futures) {
            try {
                totalRemoved.addAndGet(future.get());
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }
        
        executor.shutdown();
        System.out.println(); // New line after progress
        
        return totalRemoved.get();
    }
    
    // =============================================================================
    // PLAYER DATA PROCESSING
    // =============================================================================
    
    private static int processPlayerFile(File playerFile) {
        int totalRemoved = 0;
        boolean modified = false;
        
        String playerUuid = playerFile.getName().replace(".dat", "");
        
        try {
            NamedTag namedTag = NBTUtil.read(playerFile);
            if (!(namedTag.getTag() instanceof CompoundTag)) return 0;
            
            CompoundTag playerData = (CompoundTag) namedTag.getTag();
            
            // Process main inventory
            @SuppressWarnings("unchecked")
            ListTag<CompoundTag> inventory = (ListTag<CompoundTag>) playerData.getListTag("Inventory");
            if (inventory != null) {
                String context = "Player " + playerUuid + " | Inventory";
                int removed = processItems(inventory, context);
                if (removed > 0) {
                    totalRemoved += removed;
                    modified = true;
                }
            }
            
            // Process ender chest
            @SuppressWarnings("unchecked")
            ListTag<CompoundTag> enderItems = (ListTag<CompoundTag>) playerData.getListTag("EnderItems");
            if (enderItems != null) {
                String context = "Player " + playerUuid + " | EnderChest";
                int removed = processItems(enderItems, context);
                if (removed > 0) {
                    totalRemoved += removed;
                    modified = true;
                }
            }
            
            // Save if modified and not dry run
            if (modified && !DRY_RUN) {
                NBTUtil.write(namedTag, playerFile);
                System.out.printf("[INFO] Saved changes to player %s%n", playerUuid);
            }
            
        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process player %s: %s%n", playerUuid, e.getMessage());
        }
        
        return totalRemoved;
    }
    
    private static int processAllPlayers(Path worldPath) {
        Path playerDataDir = worldPath.resolve("playerdata");
        if (!Files.exists(playerDataDir)) {
            System.err.println("[ERROR] Playerdata directory not found: " + playerDataDir);
            return 0;
        }
        
        List<File> datFiles;
        try (Stream<Path> stream = Files.list(playerDataDir)) {
            datFiles = stream
                .filter(p -> p.toString().endsWith(".dat"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list player files: " + e.getMessage());
            return 0;
        }
        
        int totalFiles = datFiles.size();
        System.out.printf("[INFO] Found %d player data files to process%n", totalFiles);
        
        AtomicInteger totalRemoved = new AtomicInteger(0);
        AtomicInteger processed = new AtomicInteger(0);
        
        // Use parallel processing with thread pool
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Integer>> futures = new ArrayList<>();
        
        for (File datFile : datFiles) {
            futures.add(executor.submit(() -> {
                int removed = processPlayerFile(datFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                String shortUuid = datFile.getName().substring(0, Math.min(8, datFile.getName().length())) + "...";
                printProgress("Players", current, totalFiles, shortUuid);
                return removed;
            }));
        }
        
        // Wait for all tasks to complete
        for (Future<Integer> future : futures) {
            try {
                totalRemoved.addAndGet(future.get());
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }
        
        executor.shutdown();
        System.out.println(); // New line after progress
        
        return totalRemoved.get();
    }
    
    // =============================================================================
    // PROGRESS BAR
    // =============================================================================
    
    private static synchronized void printProgress(String prefix, int current, int total, String suffix) {
        int barLength = 40;
        int filled = (total > 0) ? (barLength * current / total) : barLength;
        double percent = (total > 0) ? (100.0 * current / total) : 100.0;
        
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < barLength; i++) {
            bar.append(i < filled ? "█" : "░");
        }
        
        String paddedSuffix = String.format("%-20s", suffix);
        System.out.printf("\r%s |%s| %d/%d (%.1f%%) %s", prefix, bar, current, total, percent, paddedSuffix);
    }
}
