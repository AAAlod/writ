package ke.writ.crystal.item;

/** 雷击晶石（原型）：右键生物触发雷击；直接接触会反噬使用者。 */
public class LightningCrystalItem extends LightningToolItem {

    public LightningCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean causesDirectBacklash() {
        return true;
    }

    @Override
    public String tooltipUsageKey() {
        return "writ.crystal.lightning_crystal.tooltip.usage";
    }

    @Override
    public String tooltipNoteKey() {
        return "writ.crystal.lightning_crystal.tooltip.note";
    }
}
