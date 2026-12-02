package tw.org.il.dongsheng.templeapp.model;

public class LightType {
    private Integer id;
    private String code;
    private String name;
    private Integer amount;
    private boolean enabled;
    private Integer sortOrder;

    public LightType() {
    }

    public LightType(Integer id, String code, String name, boolean enabled, Integer sortOrder) {
        this(id, code, name, null, enabled, sortOrder);
    }

    public LightType(Integer id, String code, String name, Integer amount, boolean enabled, Integer sortOrder) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.amount = amount;
        this.enabled = enabled;
        this.sortOrder = sortOrder;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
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

    public Integer getAmount() { return amount; }

    public void setAmount(Integer amount) { this.amount = amount; }

    public void setName(String name) {
        this.name = name;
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
}
