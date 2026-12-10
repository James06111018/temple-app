package tw.org.il.dongsheng.templeapp;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import tw.org.il.dongsheng.templeapp.model.CustomChar;
import tw.org.il.dongsheng.templeapp.repository.CustomCharRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteCustomCharRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.sync.ReferenceDataSyncService;
import tw.org.il.dongsheng.templeapp.util.AlertDialog;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class WordInfoController {
    @FXML private TabPane wordTabPane;
    @FXML private Label platformHintLabel;
    @FXML private Button addCharButton;

    // 僅記錄本次程式執行期間的同步日期；系統重新開啟時會重設為 null（需重新同步）
    private static LocalDate lastSyncedDate;

    private final boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
    private List<CustomChar> customChars = new ArrayList<>();
    private Consumer<String> onSelected;

    public void setOnSelected(Consumer<String> onSelected) {
        this.onSelected = onSelected;
    }

    @FXML
    public void initialize() {
        if (addCharButton != null) {
            addCharButton.setVisible(windows);
            addCharButton.setManaged(windows);
        }
        syncCustomCharsIfNeeded();
        loadCustomChars();
        platformHintLabel.setText(windows
                ? "Windows 模式：可新增造字或按「更新」開啟造字程式"
                : "macOS 模式：顯示資料庫造字字元（Windows 自造私用區字元需於 Windows 環境查看）");

        renderTabs(0);
    }

    private void renderTabs(int selectedPageIndex) {
        wordTabPane.getTabs().clear();
        for (int page = 1; page <= 16; page++) {
            Tab tab = new Tab(String.valueOf(page));
            tab.setClosable(false);
            tab.setContent(createWordGrid(page));
            wordTabPane.getTabs().add(tab);
        }
        int clamped = Math.max(0, Math.min(selectedPageIndex, 15));
        wordTabPane.getSelectionModel().select(clamped);
    }

    private void syncCustomCharsIfNeeded() {
        LocalDate today = LocalDate.now();
        if (today.equals(lastSyncedDate)) {
            return;
        }
        try {
            ReferenceDataSyncService.syncCustomChars(SQLiteDatabaseManager.getInstance());
            lastSyncedDate = today;
        } catch (SQLException ignored) {
            // 離線或雲端未設定時不阻斷開啟選字，保留 lastSyncedDate 為未同步以便下次重試
        }
    }

    @FXML
    private void onPrint() {
        AlertDialog.showInfo("造字資訊", "列印功能尚未設定");
    }

    @FXML
    private void onAddCustomChar() {
        if (!windows) {
            return;
        }
        CustomCharRepository repository = new SQLiteCustomCharRepository(SQLiteDatabaseManager.getInstance());
        String suggestedCode;
        try {
            suggestedCode = repository.nextAvailableCode();
        } catch (SQLException e) {
            AlertDialog.showError("造字資訊", "讀取造字代碼失敗：" + e.getMessage());
            return;
        }

        Dialog<CustomChar> dialog = new Dialog<>();
        dialog.setTitle("新增造字");
        dialog.setHeaderText(null);
        if (wordTabPane.getScene() != null && wordTabPane.getScene().getWindow() != null) {
            dialog.initOwner(wordTabPane.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
        }
        ButtonType confirmButton = new ButtonType("確定", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmButton, cancelButton);

        TextField codeField = new TextField(suggestedCode);
        codeField.setPromptText("例如：FA64");
        TextField charField = new TextField();
        charField.setPromptText("請貼上或輸入造字字元");
        TextField noteField = new TextField();
        noteField.setPromptText("選填");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.addRow(0, new Label("造字代碼"), codeField);
        grid.addRow(1, new Label("造字字元"), charField);
        grid.addRow(2, new Label("備註"), noteField);
        dialog.getDialogPane().setContent(grid);

        Node confirmNode = dialog.getDialogPane().lookupButton(confirmButton);
        Runnable updateDisabled = () -> confirmNode.setDisable(
                codeField.getText().trim().isEmpty() || charField.getText().trim().isEmpty()
        );
        codeField.textProperty().addListener((obs, oldVal, newVal) -> updateDisabled.run());
        charField.textProperty().addListener((obs, oldVal, newVal) -> updateDisabled.run());
        updateDisabled.run();

        dialog.setResultConverter(button -> button == confirmButton
                ? new CustomChar(null, codeField.getText().trim(), charField.getText().trim(), noteField.getText().trim(), true)
                : null);
        Platform.runLater(charField::requestFocus);

        CustomChar input = dialog.showAndWait().orElse(null);
        if (input == null) {
            return;
        }

        try {
            CustomChar saved = repository.saveOrUpdate(input.getCode(), input.getCharValue(), input.getNote(), true);
            SQLException cloudError = null;
            try {
                ReferenceDataSyncService.publishCustomChar(saved);
            } catch (SQLException ex) {
                cloudError = ex;
            }
            loadCustomChars();
            int idx = -1;
            for (int i = 0; i < customChars.size(); i++) {
                if (saved != null && saved.getCode().equalsIgnoreCase(customChars.get(i).getCode())) {
                    idx = i;
                    break;
                }
            }
            renderTabs(idx >= 0 ? idx / 50 : 0);
            if (cloudError == null) {
                AlertDialog.showInfo("造字資訊", "新增造字成功，已同步雲端");
            } else {
                AlertDialog.showWarning("造字資訊", "已儲存本機，但雲端同步失敗：" + cloudError.getMessage());
            }
        } catch (SQLException e) {
            AlertDialog.showError("造字資訊", "儲存造字失敗：" + e.getMessage());
        }
    }

    @FXML
    private void onUpdate() {
        if (!windows) {
            AlertDialog.showInfo("造字資訊", "造字功能僅支援 Windows；macOS 僅顯示造字代碼。");
            return;
        }

        openWindowsEudcEditor();
    }

    private GridPane createWordGrid(int page) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(24, 20, 20, 20));

        int wordOffset = (page - 1) * 50;
        for (int index = 0; index < 50; index++) {
            Button button = new Button();
            button.setMinSize(76, 66);
            button.setPrefSize(76, 66);
            button.setStyle("-fx-font-size: 28px; -fx-padding: 0;");

            int wordIndex = wordOffset + index;
            if (wordIndex < customChars.size()) {
                CustomChar customChar = customChars.get(wordIndex);
                String displayText = (customChar.getCharValue() != null && !customChar.getCharValue().isBlank())
                        ? customChar.getCharValue()
                        : customChar.getCode();
                button.setText(displayText);
                button.setTooltip(new javafx.scene.control.Tooltip(customChar.getCode()));
                button.setOnAction(event -> onSelect(customChar));
            }

            grid.add(button, index % 10, index / 10);
        }

        return grid;
    }

    private void onSelect(CustomChar customChar) {
        if (onSelected != null) {
            String value = (customChar.getCharValue() != null && !customChar.getCharValue().isBlank())
                    ? customChar.getCharValue()
                    : customChar.getCode();
            onSelected.accept(value);
        }

        Stage stage = (Stage) wordTabPane.getScene().getWindow();
        stage.close();
    }

    private void loadCustomChars() {
        try {
            CustomCharRepository repository = new SQLiteCustomCharRepository(SQLiteDatabaseManager.getInstance());
            repository.createTable();
            repository.seedDefaults();
            customChars = repository.findEnabled();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void openWindowsEudcEditor() {
        String osName = System.getProperty("os.name", "").toLowerCase();
        if (!osName.contains("win")) {
            return;
        }

        try {
            new ProcessBuilder("cmd", "/c", "start", "", "eudcedit.exe").start();
        } catch (IOException e) {
            AlertDialog.showError("造字資訊", "無法開啟 TrueType 造字程式");
        }
    }
}
