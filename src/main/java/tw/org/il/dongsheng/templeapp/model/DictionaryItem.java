package tw.org.il.dongsheng.templeapp.model;

public class DictionaryItem {
    private Integer id;
    private String categoryCode;
    private String code;
    private String name;
    private String description;
    private Integer amount;
    private String direction;
    private Integer defaultAmount;
    private boolean enabled;
    private Integer sortOrder;
    private Integer parentItemId;
    private String itemType;

    public DictionaryItem() {
    }

    public DictionaryItem(Integer id, String categoryCode, String code, String name, String description, Integer amount, boolean enabled, Integer sortOrder) {
        this(id, categoryCode, code, name, description, amount, null, amount, enabled, sortOrder, null);
    }

    public DictionaryItem(Integer id, String categoryCode, String code, String name, String description, Integer amount, boolean enabled, Integer sortOrder, Integer parentItemId) {
        this(id, categoryCode, code, name, description, amount, null, amount, enabled, sortOrder, parentItemId);
    }

    public DictionaryItem(Integer id, String categoryCode, String code, String name, String description, Integer amount, String direction, Integer defaultAmount, boolean enabled, Integer sortOrder, Integer parentItemId) {
        this.id = id;
        this.categoryCode = categoryCode;
        this.code = code;
        this.name = name;
        this.description = description;
        this.amount = amount;
        this.direction = direction;
        this.defaultAmount = defaultAmount;
        this.enabled = enabled;
        this.sortOrder = sortOrder;
        this.parentItemId = parentItemId;
    }

    public DictionaryItem(Integer id, String categoryCode, String code, String name, String description, Integer amount, String direction, Integer defaultAmount, boolean enabled, Integer sortOrder, Integer parentItemId, String itemType) {
        this(id, categoryCode, code, name, description, amount, direction, defaultAmount, enabled, sortOrder, parentItemId);
        this.itemType = itemType;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCategoryCode() {
        return categoryCode;
    }

    public void setCategoryCode(String categoryCode) {
        this.categoryCode = categoryCode;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getAmount() {
        return amount;
    }

    public void setAmount(Integer amount) {
        this.amount = amount;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public Integer getDefaultAmount() {
        return defaultAmount;
    }

    public void setDefaultAmount(Integer defaultAmount) {
        this.defaultAmount = defaultAmount;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getParentItemId() {
        return parentItemId;
    }

    public String getItemType() { return itemType; }

    public void setItemType(String itemType) { this.itemType = itemType; }

    public void setParentItemId(Integer parentItemId) {
        this.parentItemId = parentItemId;
    }

    @Override
    public String toString() {
        return code == null || code.isBlank() ? name : code + " - " + name;
    }
}
