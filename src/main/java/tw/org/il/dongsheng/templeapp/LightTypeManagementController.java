package tw.org.il.dongsheng.templeapp;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxTableCell;
import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDictionaryRepository;
import tw.org.il.dongsheng.templeapp.sync.ReferenceDataSyncService;
import tw.org.il.dongsheng.templeapp.util.AlertDialog;
import tw.org.il.dongsheng.templeapp.util.Util;

import java.sql.SQLException;

public class LightTypeManagementController {
    @FXML private TableView<DictionaryItem> lightTypeTable;
    @FXML private TableColumn<DictionaryItem, String> codeColumn, nameColumn, amountColumn, sortColumn;
    @FXML private TableColumn<DictionaryItem, Boolean> enabledColumn;
    @FXML private TextField codeField, nameField, amountField, sortField;
    @FXML private CheckBox enabledBox;

    private SQLiteDictionaryRepository repository;
    private DictionaryItem selectedType;

    @FXML
    public void initialize() {
        codeColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getCode()));
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getName()));
        amountColumn.setCellValueFactory(data -> {
            Integer amount = data.getValue().getDefaultAmount() == null
                    ? data.getValue().getAmount() : data.getValue().getDefaultAmount();
            return new SimpleStringProperty(amount == null ? "" : String.valueOf(amount));
        });
        sortColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getSortOrder() == null ? "" : String.valueOf(data.getValue().getSortOrder())));
        enabledColumn.setCellValueFactory(data -> new SimpleBooleanProperty(data.getValue().isEnabled()));
        enabledColumn.setCellFactory(CheckBoxTableCell.forTableColumn(enabledColumn));

        lightTypeTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> setSelectedType(newVal));
    }

    public void setRepository(SQLiteDictionaryRepository repository) {
        this.repository = repository;
        try {
            ReferenceDataSyncService.refreshDictionary(SQLiteDatabaseManager.getInstance());
        } catch (SQLException e) {
            AlertDialog.showWarning("燈種管理", "無法重新載入雲端燈種，先顯示本機資料：" + e.getMessage());
        }
        reload();
    }

    @FXML
    private void onNew() {
        selectedType = null;
        codeField.clear();
        nameField.clear();
        amountField.clear();
        sortField.clear();
        enabledBox.setSelected(true);
        lightTypeTable.getSelectionModel().clearSelection();
    }

    @FXML
    private void onSave() {
        if (Util.isBlank(nameField.getText())) {
            AlertDialog.showWarning("燈種管理", "請輸入燈種名稱");
            return;
        }

        DictionaryItem type = selectedType == null ? new DictionaryItem() : selectedType;
        type.setCode(codeField.getText());
        type.setName(nameField.getText());
        Integer amount = Util.parseInteger(amountField.getText());
        type.setAmount(amount);
        type.setDefaultAmount(amount);
        type.setEnabled(enabledBox.isSelected());
        type.setSortOrder(Util.parseInteger(sortField.getText()));
        if (type.getId() == null) {
            type.setItemType("LIGHT");
            type.setParentItemId(null);
        }
        boolean newItem = type.getId() == null;

        try {
            if (newItem) {
                repository.saveItem(type, AuthSession.getCurrentOperatorName());
            } else {
                repository.updateItem(type, AuthSession.getCurrentOperatorName());
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        SQLException syncError = null;
        try {
            ReferenceDataSyncService.publish(type, AuthSession.getCurrentOperatorName(), repository, newItem);
        } catch (SQLException e) {
            syncError = e;
        }
        reload();
        lightTypeTable.getItems().stream()
                .filter(item -> type.getId().equals(item.getId()))
                .findFirst()
                .ifPresent(item -> lightTypeTable.getSelectionModel().select(item));
        if (syncError == null) {
            AlertDialog.showInfo("燈種管理", "儲存成功，已同步雲端");
        } else {
            AlertDialog.showWarning("燈種管理", "已儲存本機，但雲端同步失敗：" + syncError.getMessage());
        }
    }

    private void reload() {
        if (repository == null) {
            return;
        }
        try {
            lightTypeTable.setItems(FXCollections.observableArrayList(
                    repository.findHouseholdLightTypes()
            ));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void setSelectedType(DictionaryItem type) {
        selectedType = type;
        if (type == null) {
            return;
        }
        codeField.setText(type.getCode());
        nameField.setText(type.getName());
        Integer amount = type.getDefaultAmount() == null ? type.getAmount() : type.getDefaultAmount();
        amountField.setText(amount == null ? "" : String.valueOf(amount));
        sortField.setText(type.getSortOrder() == null ? "" : String.valueOf(type.getSortOrder()));
        enabledBox.setSelected(type.isEnabled());
    }
}
