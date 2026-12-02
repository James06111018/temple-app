package tw.org.il.dongsheng.templeapp;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDictionaryRepository;
import tw.org.il.dongsheng.templeapp.sync.ReferenceDataSyncService;
import tw.org.il.dongsheng.templeapp.util.AlertDialog;
import tw.org.il.dongsheng.templeapp.util.Util;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class DictionaryController {
    @FXML private TableView<DictionaryItem> categoryTable;
    @FXML private TableView<DictionaryItem> summaryTable;
    @FXML private TableView<DictionaryItem> deleteReasonTable;
    @FXML private TableView<DictionaryItem> supplementReasonTable;
    @FXML private TableColumn<DictionaryItem, String> categoryCodeColumn;
    @FXML private TableColumn<DictionaryItem, String> categoryNameColumn;
    @FXML private TableColumn<DictionaryItem, String> categoryDirectionColumn;
    @FXML private TableColumn<DictionaryItem, String> categoryDefaultAmountColumn;
    @FXML private TableColumn<DictionaryItem, String> categoryEnabledColumn;
    @FXML private TableColumn<DictionaryItem, String> categorySortColumn;
    @FXML private TableColumn<DictionaryItem, String> summaryCodeColumn;
    @FXML private TableColumn<DictionaryItem, String> summaryNameColumn;
    @FXML private TableColumn<DictionaryItem, String> summaryDescriptionColumn;
    @FXML private TableColumn<DictionaryItem, String> summarySortColumn;
    @FXML private TableColumn<DictionaryItem, String> deleteReasonCodeColumn;
    @FXML private TableColumn<DictionaryItem, String> deleteReasonNameColumn;
    @FXML private TableColumn<DictionaryItem, String> deleteReasonSortColumn;
    @FXML private TableColumn<DictionaryItem, String> supplementReasonCodeColumn;
    @FXML private TableColumn<DictionaryItem, String> supplementReasonNameColumn;
    @FXML private TableColumn<DictionaryItem, String> supplementReasonSortColumn;

    private SQLiteDictionaryRepository repository;

    @FXML
    public void initialize() {
        repository = new SQLiteDictionaryRepository(SQLiteDatabaseManager.getInstance());
        try {
            repository.createTable();
            ReferenceDataSyncService.refreshDictionary(SQLiteDatabaseManager.getInstance());
        } catch (SQLException e) {
            AlertDialog.showWarning("詞彙設定", "無法重新載入雲端詞彙，先顯示本機資料：" + e.getMessage());
        }

        setupColumns();
        categoryTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> reloadSummaries()
        );
        reloadAll();
    }

    private void setupColumns() {
        categoryCodeColumn.setCellValueFactory(data -> text(data.getValue().getCode()));
        categoryNameColumn.setCellValueFactory(data -> text(data.getValue().getName()));
        categoryDirectionColumn.setCellValueFactory(data -> text(data.getValue().getDirection()));
        categoryDefaultAmountColumn.setCellValueFactory(data -> text(amountText(data.getValue())));
        categoryEnabledColumn.setCellValueFactory(data -> text(data.getValue().isEnabled() ? "V" : ""));
        categorySortColumn.setCellValueFactory(data -> text(sortText(data.getValue())));
        summaryCodeColumn.setCellValueFactory(data -> text(data.getValue().getCode()));
        summaryNameColumn.setCellValueFactory(data -> text(data.getValue().getName()));
        summaryDescriptionColumn.setCellValueFactory(data -> text(data.getValue().getDescription()));
        summarySortColumn.setCellValueFactory(data -> text(sortText(data.getValue())));
        deleteReasonCodeColumn.setCellValueFactory(data -> text(data.getValue().getCode()));
        deleteReasonNameColumn.setCellValueFactory(data -> text(data.getValue().getName()));
        deleteReasonSortColumn.setCellValueFactory(data -> text(sortText(data.getValue())));
        supplementReasonCodeColumn.setCellValueFactory(data -> text(data.getValue().getCode()));
        supplementReasonNameColumn.setCellValueFactory(data -> text(data.getValue().getName()));
        supplementReasonSortColumn.setCellValueFactory(data -> text(sortText(data.getValue())));
    }

    private SimpleStringProperty text(String value) {
        return new SimpleStringProperty(value == null ? "" : value);
    }

    private String amountText(DictionaryItem item) {
        Integer amount = item.getDefaultAmount() == null ? item.getAmount() : item.getDefaultAmount();
        return amount == null ? "" : String.valueOf(amount);
    }

    private String sortText(DictionaryItem item) {
        return item.getSortOrder() == null ? "" : String.valueOf(item.getSortOrder());
    }

    @FXML
    private void onNewCategory() {
        editItem("新增類別", null, null, "DONATION");
    }

    @FXML
    private void onEditCategory() {
        DictionaryItem selected = categoryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertDialog.showInfo("詞彙設定", "請先選擇類別");
            return;
        }
        editItem("修改類別", null, selected, selected.getItemType());
    }

    @FXML
    private void onNewSummary() {
        DictionaryItem category = categoryTable.getSelectionModel().getSelectedItem();
        if (category == null) {
            AlertDialog.showInfo("詞彙設定", "請先選擇所屬類別");
            return;
        }
        if (!"DONATION".equals(category.getItemType())) {
            AlertDialog.showInfo("詞彙設定", "燈種不使用款項摘要");
            return;
        }
        editItem("新增款項摘要", category.getId(), null, "DONATION");
    }

    @FXML
    private void onEditSummary() {
        DictionaryItem selected = summaryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertDialog.showInfo("詞彙設定", "請先選擇款項摘要");
            return;
        }
        editItem("修改款項摘要", selected.getParentItemId(), selected, "DONATION");
    }

    @FXML
    private void onNewDeleteReason() {
        editItem("新增刪除原因", null, null, "DELETE_REASON");
    }

    @FXML
    private void onEditDeleteReason() {
        editReason("刪除原因", deleteReasonTable.getSelectionModel().getSelectedItem(), "DELETE_REASON");
    }

    @FXML
    private void onNewSupplementReason() {
        editItem("新增補據原因", null, null, "SUPPLEMENT_REASON");
    }

    @FXML
    private void onEditSupplementReason() {
        editReason("補據原因", supplementReasonTable.getSelectionModel().getSelectedItem(), "SUPPLEMENT_REASON");
    }

    private void editReason(String rootName, DictionaryItem item, String itemType) {
        if (item == null) {
            AlertDialog.showInfo("詞彙設定", "請先選擇" + rootName);
            return;
        }
        editItem("修改" + rootName, item.getParentItemId(), item, itemType);
    }

    private void editItem(String title, Integer parentItemId, DictionaryItem item, String itemType) {
        Optional<DictionaryItem> result = showItemDialog(title, item, itemType, parentItemId);
        if (result.isEmpty()) {
            return;
        }

        DictionaryItem edited = result.get();
        edited.setParentItemId(parentItemId);
        if (parentItemId != null || !List.of("DONATION", "LIGHT").contains(edited.getItemType())) {
            edited.setItemType(itemType);
        }
        boolean newItem = edited.getId() == null;
        try {
            if (newItem) {
                repository.saveItem(edited, AuthSession.getCurrentOperatorName());
            } else {
                repository.updateItem(edited, AuthSession.getCurrentOperatorName());
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        SQLException syncError = null;
        try {
            ReferenceDataSyncService.publish(edited, AuthSession.getCurrentOperatorName(), repository, newItem);
        } catch (SQLException e) {
            syncError = e;
        }
        reloadAll();
        selectEditedItem(edited.getId(), parentItemId, edited.getItemType());
        if (syncError == null) {
            AlertDialog.showInfo("詞彙設定", "儲存成功，已同步雲端");
        } else {
            AlertDialog.showWarning("詞彙設定", "已儲存本機，但雲端同步失敗：" + syncError.getMessage());
        }
    }

    private Optional<DictionaryItem> showItemDialog(String title, DictionaryItem item, String itemType, Integer parentItemId) {
        Dialog<DictionaryItem> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Window window = categoryTable.getScene() == null ? null : categoryTable.getScene().getWindow();
        if (window != null) dialog.initOwner(window);

        boolean categoryItem = "DONATION".equals(itemType) && parentItemId == null;
        boolean rootCategory = parentItemId == null && List.of("DONATION", "LIGHT").contains(itemType);
        TextField codeField = new TextField(item == null ? "" : safe(item.getCode()));
        TextField nameField = new TextField(item == null ? "" : safe(item.getName()));
        ComboBox<String> directionBox = new ComboBox<>(FXCollections.observableArrayList("+", "-"));
        directionBox.setValue(item == null || Util.isBlank(item.getDirection()) ? "+" : item.getDirection());
        TextField amountField = new TextField(item == null || item.getDefaultAmount() == null
                ? item == null || item.getAmount() == null ? "" : String.valueOf(item.getAmount())
                : String.valueOf(item.getDefaultAmount()));
        TextField sortField = new TextField(item == null || item.getSortOrder() == null ? "" : String.valueOf(item.getSortOrder()));
        ComboBox<CategoryKind> categoryKindBox = new ComboBox<>(FXCollections.observableArrayList(
                new CategoryKind("DONATION", "款項類別"),
                new CategoryKind("LIGHT", "燈種")
        ));
        categoryKindBox.getSelectionModel().select("LIGHT".equals(itemType) ? 1 : 0);
        CheckBox enabledBox = new CheckBox();
        enabledBox.setSelected(item == null || item.isEnabled());
        TextArea descriptionField = new TextArea(item == null ? "" : safe(item.getDescription()));
        descriptionField.setPrefRowCount(3);

        GridPane form = new GridPane();
        form.setPadding(new Insets(12));
        form.setHgap(8);
        form.setVgap(8);
        form.addRow(0, new Label(categoryItem ? "代碼" : "編號"), codeField);
        form.addRow(1, new Label("名稱"), nameField);
        int row = 2;
        if (rootCategory) {
            form.addRow(row++, new Label("類型"), categoryKindBox);
        }
        if (categoryItem) {
            form.addRow(row++, new Label("收(+)付(-)"), directionBox);
            form.addRow(row++, new Label("預設金額"), amountField);
        }
        form.addRow(row++, new Label("排序"), sortField);
        form.addRow(row++, new Label("啟用"), enabledBox);
        form.addRow(row, new Label("說明"), descriptionField);
        dialog.getDialogPane().setContent(form);

        Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (Util.isBlank(nameField.getText())) {
                AlertDialog.showWarning("詞彙設定", "請輸入名稱");
                event.consume();
            }
        });
        dialog.setResultConverter(button -> {
            if (button != ButtonType.OK) return null;
            DictionaryItem edited = item == null ? new DictionaryItem() : item;
            if (rootCategory) {
                edited.setItemType(categoryKindBox.getValue() == null ? "DONATION" : categoryKindBox.getValue().value());
            }
            edited.setCode(codeField.getText() == null ? null : codeField.getText().trim());
            edited.setName(nameField.getText().trim());
            if (categoryItem) {
                Integer amount = Util.parseInteger(amountField.getText());
                edited.setDirection(directionBox.getValue());
                edited.setAmount(amount);
                edited.setDefaultAmount(amount);
            }
            edited.setSortOrder(Util.parseInteger(sortField.getText()));
            edited.setEnabled(enabledBox.isSelected());
            edited.setDescription(descriptionField.getText());
            return edited;
        });
        return dialog.showAndWait();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private void reloadAll() {
        reloadCategories();
        reloadReasons();
    }

    private void reloadCategories() {
        try {
            Integer selectedId = categoryTable.getSelectionModel().getSelectedItem() == null
                    ? null : categoryTable.getSelectionModel().getSelectedItem().getId();
            List<DictionaryItem> categoryItems = new java.util.ArrayList<>(repository.findRootsByType("DONATION"));
            categoryItems.addAll(repository.findRootsByType("LIGHT"));
            categoryItems.sort(java.util.Comparator.comparing(
                    item -> item.getSortOrder() == null ? item.getId() : item.getSortOrder()
            ));
            categoryTable.setItems(FXCollections.observableArrayList(categoryItems));
            if (selectedId != null) selectById(categoryTable, selectedId);
            if (categoryTable.getSelectionModel().getSelectedItem() == null && !categoryTable.getItems().isEmpty()) {
                categoryTable.getSelectionModel().selectFirst();
            }
            reloadSummaries();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void reloadSummaries() {
        DictionaryItem selected = categoryTable.getSelectionModel().getSelectedItem();
        if (selected == null || !"DONATION".equals(selected.getItemType())) {
            summaryTable.getItems().clear();
            return;
        }
        try {
            summaryTable.setItems(FXCollections.observableArrayList(repository.findChildrenByType("DONATION", selected.getId())));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void reloadReasons() {
        try {
            deleteReasonTable.setItems(FXCollections.observableArrayList(repository.findItemsByItemType("DELETE_REASON")));
            supplementReasonTable.setItems(FXCollections.observableArrayList(repository.findItemsByItemType("SUPPLEMENT_REASON")));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void selectEditedItem(Integer id, Integer parentItemId, String itemType) {
        if (id == null) return;
        if (List.of("DONATION", "LIGHT").contains(itemType) && parentItemId == null) {
            selectById(categoryTable, id);
            return;
        }
        if ("DONATION".equals(itemType)) selectById(summaryTable, id);
        else if ("DELETE_REASON".equals(itemType)) selectById(deleteReasonTable, id);
        else if ("SUPPLEMENT_REASON".equals(itemType)) selectById(supplementReasonTable, id);
    }

    private boolean selectById(TableView<DictionaryItem> table, Integer id) {
        return table.getItems().stream()
                .filter(item -> id.equals(item.getId()))
                .findFirst()
                .map(item -> {
                    table.getSelectionModel().select(item);
                    return true;
                }).orElse(false);
    }

    private record CategoryKind(String value, String label) {
        @Override
        public String toString() {
            return label;
        }
    }
}
