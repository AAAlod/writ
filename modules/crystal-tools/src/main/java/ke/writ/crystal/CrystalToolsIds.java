package ke.writ.crystal;

/**
 * 正式交付使用的标识常量。纯 Java、不引用任何 Minecraft 类型，便于独立单元测试与宿主导入核对。
 */
public final class CrystalToolsIds {

    /** 正式资源命名空间（与开发外壳 mod id 分开）。 */
    public static final String NAMESPACE = "writ";

    /** 阶段 04 物品 ID 路径，完整 ID 为 {@code writ:enlightenment_crystal}。 */
    public static final String ENLIGHTENMENT_CRYSTAL_PATH = "enlightenment_crystal";

    /** 阶段 05 原型物品 ID 路径。 */
    public static final String LIGHTNING_CRYSTAL_PATH = "lightning_crystal";
    public static final String LIGHTNING_STAFF_PATH = "lightning_staff";

    /** 阶段 05 原型反噬伤害类型（数据包注册）。 */
    public static final String LIGHTNING_BACKLASH_DAMAGE_PATH = "lightning_backlash";
    public static final String LIGHTNING_BACKLASH_DAMAGE_ID = NAMESPACE + ":" + LIGHTNING_BACKLASH_DAMAGE_PATH;

    /** 战利品修改器 ID（= data/writ/loot_modifiers/&lt;path&gt;.json）。 */
    public static final String END_CITY_LOOT_MODIFIER_PATH = "enlightenment_crystal_end_city";

    /** 战利品修改器 ID 完整形式。 */
    public static final String END_CITY_LOOT_MODIFIER_ID =
            NAMESPACE + ":" + END_CITY_LOOT_MODIFIER_PATH;

    /** 战利品修改器序列化器 ID（JSON 的 type 字段）。 */
    public static final String END_CITY_LOOT_MODIFIER_SERIALIZER_PATH = "end_city_enlightenment";

    /** 服务端存档级配置文件名。 */
    public static final String SERVER_CONFIG_FILE = "writ-crystal-tools-server.toml";

    private CrystalToolsIds() {
    }
}
