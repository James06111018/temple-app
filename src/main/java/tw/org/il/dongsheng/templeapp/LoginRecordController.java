package tw.org.il.dongsheng.templeapp;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import tw.org.il.dongsheng.templeapp.model.LoginRecord;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteAuthRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.util.AlertDialog;
import tw.org.il.dongsheng.templeapp.util.PaginationBar;
import tw.org.il.dongsheng.templeapp.sync.SyncConfig;
import tw.org.il.dongsheng.templeapp.sync.SyncServiceFactory;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.DateTimeException;

public class LoginRecordController {

    @FXML private ComboBox<String> operatorBox;
    @FXML private javafx.scene.control.TextField startDateField, endDateField;
    @FXML private TableView<LoginRecord> loginRecordTable;
    @FXML private TableColumn<LoginRecord, String> loginDateColumn, loginTimeColumn, computerNameColumn,
            operatorColumn, logoutDateColumn, logoutTimeColumn;
    @FXML private PaginationBar loginRecordPageBar;

    private SQLiteAuthRepository repository;

    @FXML
    private void initialize() {
        repository = new SQLiteAuthRepository(SQLiteDatabaseManager.getInstance());
        loginDateColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getLoginDate()));
        loginTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getLoginTime()));
        computerNameColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getComputerName()));
        operatorColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getOperator()));
        logoutDateColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getLogoutDate()));
        logoutTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getLogoutTime()));
        try {
            repository.createTables();
            operatorBox.setItems(FXCollections.observableArrayList(
                    repository.findAllUsers().stream().map(user -> user.getDisplayName()).toList()
            ));
        } catch (SQLException e) {
            AlertDialog.showError("登入紀錄", "初始化登入紀錄失敗：" + e.getMessage());
        }
        String today = toRocDate(LocalDate.now());
        startDateField.setText(today);
        endDateField.setText(today);
        onSearch();
        loadCloudRecords();
    }

    @FXML
    private void onSearchNotLoggedOut() {
        search(true);
    }

    @FXML
    private void onSearch() {
        search(false);
    }

    private void search(boolean onlyNotLoggedOut) {
        LocalDate start = parseRocDate(startDateField.getText());
        LocalDate end = parseRocDate(endDateField.getText());
        if (start == null || end == null) {
            AlertDialog.showWarning("登入紀錄", "請輸入有效的起迄日期，格式例如 115.12.02。");
            return;
        }
        if (start.isAfter(end)) {
            AlertDialog.showWarning("登入紀錄", "起始日期不可晚於結束日期。");
            return;
        }
        try {
            var records = repository.findLoginRecords(
                    toRocDate(start), toRocDate(end), operatorBox.getValue(), onlyNotLoggedOut);
            loginRecordTable.setItems(FXCollections.observableArrayList(records));
            loginRecordPageBar.setTotalCount(records.size());
            loginRecordPageBar.setCurrentIndex(0);
            if (onlyNotLoggedOut && records.isEmpty()) {
                AlertDialog.showInfo("登入紀錄", "所選日期區間沒有未登出的登入資料。");
            }
        } catch (SQLException e) {
            AlertDialog.showError("登入紀錄", "查詢登入紀錄失敗：" + e.getMessage());
        }
    }

    private void loadCloudRecords() {
        Thread thread = new Thread(() -> {
            try {
                var syncService = SyncServiceFactory.create(SyncConfig.load());
                var records = syncService.pullLoginRecords();
                Platform.runLater(() -> {
                    onSearch();
                    System.out.println("已從雲端同步登入紀錄：" + records.size() + " 筆");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> AlertDialog.showWarning(
                        "登入紀錄同步", "無法載入雲端登入紀錄，先顯示本機資料：" + ex.getMessage()));
            }
        }, "login-record-cloud-load");
        thread.setDaemon(true);
        thread.start();
    }

    private LocalDate parseRocDate(String value) {
        if (value == null || !value.trim().matches("\\d{2,3}\\.\\d{1,2}\\.\\d{1,2}")) return null;
        try {
            String[] parts = value.trim().split("\\.");
            return LocalDate.of(Integer.parseInt(parts[0]) + 1911,
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException | DateTimeException ex) {
            return null;
        }
    }

    private String toRocDate(LocalDate date) {
        return "%03d.%02d.%02d".formatted(date.getYear() - 1911, date.getMonthValue(), date.getDayOfMonth());
    }
}
