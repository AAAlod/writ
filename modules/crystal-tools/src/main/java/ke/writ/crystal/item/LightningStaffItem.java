package ke.writ.crystal.item;

/** 雷击法杖（原型）：右键生物触发雷击；免除晶石那一下直接接触反噬。 */
public class LightningStaffItem extends LightningToolItem {

    public LightningStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean causesDirectBacklash() {
        return false;
    }

    @Override
    public String tooltipUsageKey() {
        return "writ.crystal.lightning_staff.tooltip.usage";
    }

    @Override
    public String tooltipNoteKey() {
        return "writ.crystal.lightning_staff.tooltip.note";
    }
}
