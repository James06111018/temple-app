package tw.org.il.dongsheng.templeapp;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.model.Donation;
import tw.org.il.dongsheng.templeapp.model.LightMember;
import tw.org.il.dongsheng.templeapp.model.MemberBatchUpdateRequest;
import tw.org.il.dongsheng.templeapp.repository.DonationRepository;
import tw.org.il.dongsheng.templeapp.repository.LightMemberRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteAddressRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDictionaryRepository;
import tw.org.il.dongsheng.templeapp.sync.ReferenceDataSyncService;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDonationRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteHouseholdLightRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteLightMemberRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteSystemSettingsRepository;
import tw.org.il.dongsheng.templeapp.service.DonationService;
import tw.org.il.dongsheng.templeapp.service.LightMemberService;
import tw.org.il.dongsheng.templeapp.util.AlertDialog;
import tw.org.il.dongsheng.templeapp.util.AreaUtil;
import tw.org.il.dongsheng.templeapp.util.DonationReceiptReportBuilder;
import tw.org.il.dongsheng.templeapp.util.LightReportBuilder;
import tw.org.il.dongsheng.templeapp.util.MemberCalendar;
import tw.org.il.dongsheng.templeapp.util.PaginationBar;
import tw.org.il.dongsheng.templeapp.util.PrintPreferences;
import tw.org.il.dongsheng.templeapp.util.PrintPreview;
import tw.org.il.dongsheng.templeapp.util.Util;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static tw.org.il.dongsheng.templeapp.util.Util.parseDate;

/**
 * 信眾點燈 / 中元普渡 共用頁面
 */
public class LightController {

    private DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private LightMemberService lightService;
    private DonationService donationService;
    private SQLiteAddressRepository addressRepository;
    private SQLiteDictionaryRepository dictionaryRepository;
    private SQLiteHouseholdLightRepository householdLightRepository;

    @FXML GridPane memberInputGrid;
    @FXML private TextField idField, nameField, phoneField, zipCodeField, addressField
            , birthSunField, birthMoonField, ageField, zodiacField, yearCycleField, hourField
            , memberNoteField, contactField, idNumberField, sortField, aField, bField;
    @FXML private ComboBox<String> genderBox, cityBox, distBox, mailBox;
    @FXML private CheckBox deceasedCheckBox;

    @FXML GridPane donateInputGrid;
    @FXML private ComboBox<DictionaryItem> donateTypeField;
    @FXML private TextField receiptNoField, extraNoField, amountField, summaryField, donateNoteField
            , otherNoteField, donorNoField, lightNoField, shouldPayField;
    @FXML private DatePicker donateDateField;

    @FXML private Button generateIdButton, saveButton, delButton, prevButton, nextButton, btnWord, btnToggle; //btnContact
    @FXML private HBox donationButtonBox;
    @FXML private Button donationPrimaryButton, donationSecondaryButton, donationDeleteButton, donationSupplementButton;
    @FXML private Button amountKeypadButton, summaryPhraseButton, familyPhraseButton;

    @FXML private SplitPane splitPane;
    private boolean isSplitMember = true;

    @FXML
    private TableView<LightMember> memberTable;
    @FXML private TableColumn<LightMember, String> colName, colMail, colSolar, colLunar, colZodiac, colEra, colHour, colGender
            , colAddress, colPhone, colZipCode;
    @FXML private TableColumn<LightMember, Integer> colId, colAge;

    @FXML
    private TableView<Donation> donationTable;
    @FXML private TableColumn<Donation, String> colReceiptNo, colDonateDate, colExtraNo, colDonationType, colSummary, colDonateNote
            , colOtherNote, colDonorNo, colLightNo, colSeqNo, coCreator;
    @FXML private TableColumn<Donation, Integer> colAmount, colShouldPay;

    @FXML private PaginationBar memberPageBar, donationPageBar;

    private List<LightMember> allMember = new LinkedList<>(); // 查詢的信眾，所有的家屬(含自已)
    private Map<String, String> categoryMap = new LinkedHashMap<>(); // 捐款類別資料: id, code-name
    private LightMember referenceMember;
    private boolean addMode = false;
    private DonationMode donationMode = DonationMode.BROWSE;
    private boolean loadingMemberData = false;

    private String type;

    public void setType(String type) {
        this.type = type;
    }

    @FXML
    public void initialize() {
        System.out.println("View LightController 初始化中...");

        idField.setOnAction(event -> onSearch());
        nameField.setOnAction(event -> onSearch());
        phoneField.setOnAction(event -> onSearch());

        UnaryOperator<TextFormatter.Change> dateFilter = change -> {
            if (!change.isContentChange()) {
                return change;
            }
            String text;
            try {
                text = change.getControlNewText();
            } catch (IllegalArgumentException ex) {
                return change;
            }
            if (text.matches("\\d{0,3}(\\.\\d{0,2}){0,2}\\+?")) {
                return change;
            }
            return null;
        };

        birthSunField.setTextFormatter(new TextFormatter<>(dateFilter));
        birthMoonField.setTextFormatter(new TextFormatter<>(dateFilter));

        birthSunField.focusedProperty().addListener((obs, oldVal, focused) -> {
            if (!focused) {
                birthSunField.setText(normalizeRocDate(birthSunField.getText()));
                refreshBirthDerivedFields(true);
            }
        });
        birthMoonField.focusedProperty().addListener((obs, oldVal, focused) -> {
            if (!focused) {
                birthMoonField.setText(normalizeRocDate(birthMoonField.getText()));
                refreshBirthDerivedFields(false);
            }
        });
        birthMoonField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!isValidRocDateFormat(newVal)) {
                return;
            }
            refreshBirthDerivedFields(false);
        });

        Map<String, List<String>> areaMap = AreaUtil.getAllTaiwanAreas();
        cityBox.getItems().add("");
        cityBox.getItems().addAll(areaMap.keySet());
        cityBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            distBox.getItems().clear();
            distBox.getSelectionModel().clearSelection();
            if (newVal != null && !newVal.isBlank()) {
                distBox.getItems().addAll(areaMap.get(newVal));
            }
        });
        distBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && !loadingMemberData) {
                zipCodeField.setText(AreaUtil.getZipCode(newVal));
                addressField.setText(AreaUtil.getAddressPrefix(cityBox.getValue(), newVal));
            }
        });

//        showTooltip(btnContact, "連結往來寺廟");
        showTooltip(btnWord, "造字資訊");

        // 讓分割線不接受滑鼠事件
        Platform.runLater(() -> {
            splitPane.lookupAll(".split-pane-divider").forEach(node -> {
                node.setMouseTransparent(true);
            });
        });
        // 左側會員資訊與右側捐款資料維持精簡比例，點擊左移按鈕後才展開右側捐款表格。
        splitPane.setDividerPositions(0.85);

        // 視窗變動時維持比例（重要）
        splitPane.widthProperty().addListener((obs, oldVal, newVal) -> {
            splitPane.setDividerPositions(isSplitMember ? 0.85 : 0.0);
        });

        // 設定每個欄位對應 LightMember 類別的屬性名稱 (變數名)
        colId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colId.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) { // 這裡改為 Integer
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(Util.stringFormat(item));
                }
            }
        });
        colName.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                data.getValue() == null ? "" : data.getValue().getDisplayName()));
        colMail.setCellValueFactory(new PropertyValueFactory<>("isMail"));
        colSolar.setCellValueFactory(new PropertyValueFactory<>("birthDate"));
        colLunar.setCellValueFactory(new PropertyValueFactory<>("lunarBirthDate"));
        colAge.setCellValueFactory(new PropertyValueFactory<>("age"));
        colZodiac.setCellValueFactory(new PropertyValueFactory<>("zodiac"));
        colEra.setCellValueFactory(new PropertyValueFactory<>("zodiacYear"));
        colHour.setCellValueFactory(new PropertyValueFactory<>("birthTime"));
        colGender.setCellValueFactory(new PropertyValueFactory<>("gender"));
        colAddress.setCellValueFactory(new PropertyValueFactory<>("address"));
        colPhone.setCellValueFactory(new PropertyValueFactory<>("phone"));
        colZipCode.setCellValueFactory(new PropertyValueFactory<>("zipCode"));

        memberTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                memberPageBar.setCurrentIndex(memberTable.getSelectionModel().getSelectedIndex());
                setMemberData(newVal);
                referenceMember = newVal;
                try {
                    executeDonationSearch();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            } else {
                clearDonationTable();
            }
            updateMemberNavigationButtons();
        });

        memberPageBar.setTotalCount(0);
        memberPageBar.setOnAction(() -> selectTableRow(memberTable, memberPageBar.getCurrentIndex()));
        updateMemberNavigationButtons();

        // 設定每個欄位對應 Donation 類別的屬性名稱 (變數名)
        colReceiptNo.setCellValueFactory(new PropertyValueFactory<>("receiptNo"));
        colReceiptNo.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setText(null);
                } else {
                    String trimmed = item.trim();
                    try {
                        setText(Util.stringFormat(Integer.parseInt(trimmed)));
                    } catch (NumberFormatException ex) {
                        setText(trimmed);
                    }
                }
            }
        });
        colDonateDate.setCellValueFactory(new PropertyValueFactory<>("donateDate"));
        colExtraNo.setCellValueFactory(new PropertyValueFactory<>("extraNo"));
        colAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        colDonationType.setCellValueFactory(new PropertyValueFactory<>("donateType"));
        colDonationType.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if(empty || item == null) {
                    setText(null);
                } else {
                    String category = categoryMap.get(item.trim());
                    setText(category == null ? item : category);
                }
            }
        });
        colSummary.setCellValueFactory(new PropertyValueFactory<>("summary"));
        colDonateNote.setCellValueFactory(new PropertyValueFactory<>("donateNote"));
        colOtherNote.setCellValueFactory(new PropertyValueFactory<>("otherNote"));
        colDonorNo.setCellValueFactory(new PropertyValueFactory<>("donorNo"));
        colLightNo.setCellValueFactory(new PropertyValueFactory<>("lightNo"));
        colShouldPay.setCellValueFactory(new PropertyValueFactory<>("shouldPay"));
//        colSeqNo.setCellValueFactory(new PropertyValueFactory<>(""));
        coCreator.setCellValueFactory(new PropertyValueFactory<>("creator"));

        donationPageBar.setTotalCount(0);
        donationPageBar.setOnAction(() -> selectTableRow(donationTable, donationPageBar.getCurrentIndex()));
        donationTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (donationMode == DonationMode.EDIT && newVal != null) {
                setDonationData(newVal);
            }
        });
        setDonationMode(DonationMode.BROWSE);
        setDonationAvailable(false);
    }

    public void initData() {
        try {
            if (type.equals("light") || type.equals("ghost")) {
                SQLiteDatabaseManager manager = SQLiteDatabaseManager.getInstance();
                LightMemberRepository lightMemberRepo = new SQLiteLightMemberRepository(manager);
                lightMemberRepo.createTable();
                lightService = new LightMemberService(lightMemberRepo);

                DonationRepository donationRepo = new SQLiteDonationRepository(manager);
                donationRepo.createTable();
                donationService = new DonationService(donationRepo);

                addressRepository = new SQLiteAddressRepository(manager);
                addressRepository.createTable();

                householdLightRepository = new SQLiteHouseholdLightRepository(manager);
                householdLightRepository.createTable();

                dictionaryRepository = new SQLiteDictionaryRepository(manager);
                dictionaryRepository.migrateFromLegacy();

                // 捐款作業
                initDonation();

            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void initDonation() {
        try {
            String dictionaryType = "ghost".equals(type)
                    ? SQLiteDictionaryRepository.TYPE_DONATION_GHOST
                    : SQLiteDictionaryRepository.TYPE_DONATION_LIGHT;
            List<DictionaryItem> categories = dictionaryRepository.findEnabledItemsByType(dictionaryType);
            donateTypeField.setItems(Util.toObservableList(categories));
            categoryMap.clear();
            dictionaryRepository.findRootsByType("DONATION").forEach(item -> {
                categoryMap.put(String.valueOf(item.getId()), item.toString());
                if (item.getCode() != null && !item.getCode().isBlank()) {
                    categoryMap.put(item.getCode().trim(), item.toString());
                }
            });

            donateTypeField.setOnAction(e -> {
                DictionaryItem d = donateTypeField.getValue();
                if (d != null) {
                    Integer defaultAmount = d.getDefaultAmount() == null ? d.getAmount() : d.getDefaultAmount();
                    amountField.setText(defaultAmount == null ? "" : String.valueOf(defaultAmount));
                }
            });
            donateDateField.setConverter(new StringConverter<>() {
                @Override
                public String toString(LocalDate date) {
                    if (date != null) {
                        return dateFormatter.format(date);
                    }
                    return "";
                }

                @Override
                public LocalDate fromString(String string) {
                    if (string != null && !string.isEmpty()) {
                        return LocalDate.parse(string, dateFormatter);
                    }
                    return null;
                }
            });
            donateDateField.focusedProperty().addListener((obs, oldVal, newVal) -> {
                if (!newVal) {
                    try {
                        donateDateField.setValue(
                                donateDateField.getConverter().fromString(donateDateField.getEditor().getText()));
                    } catch (Exception e) {
                        donateDateField.getEditor().clear();
                    }
                }
            });
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

    }

    @FXML
    public void onGenerateId() {
        if (warnIfDonationEditing()) {
            return;
        }

        try {
            LightMember reservedMember = lightService.reserveBlankMember();
            String result = Util.stringFormat(reservedMember.getId());

            LightMember previousMember = referenceMember;
            boolean useReference = false;
            if (previousMember != null) {
                useReference = AlertDialog.showConfirm(
                        "參照地址",
                        "是否要參照前一位香客的地址和電話資料？\n\n（ " +
                                Util.emptyToDefault(previousMember.getAddress(), "無地址資料") +
                                " ）"
                );
            }

            clearForm(memberInputGrid);
            clearForm(donateInputGrid);
            clearAllErrors();
            clearDonationErrors();

            idField.setText(result);
            if (useReference) {
                phoneField.setText(previousMember.getPhone());
                zipCodeField.setText(previousMember.getZipCode());
                addressField.setText(previousMember.getAddress());
            }

            allMember.clear();
            memberTable.getItems().clear();
            memberPageBar.setTotalCount(0);
            memberTable.getSelectionModel().clearSelection();
            donationTable.getItems().clear();
            donationPageBar.setTotalCount(0);
            setAddMode(true);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onSearch() {
        if (warnIfDonationEditing()) {
            return;
        }
        clearAllErrors();

        String id = idField.getText();
        String name = nameField.getText();
        String phone = phoneField.getText();
        if(Util.isEmpty(id) && Util.isEmpty(name) && Util.isEmpty(phone)) {
            AlertDialog.showInfo("信眾點燈", "請至少輸入電腦編號、姓名或電話其中一項");
            return;
        }

        executeMemberSearch();
    }

    @FXML
    public void onDeleteMember() {
        if (warnIfDonationEditing()) {
            return;
        }

        LightMember selectedMember = memberTable.getSelectionModel().getSelectedItem();
        Integer memberId = selectedMember == null
                ? Util.parseInteger(Util.trimLeadingZeros(idField.getText()))
                : selectedMember.getId();
        if (memberId == null) {
            AlertDialog.showWarning("信眾點燈", "請先選擇要刪除的信眾資料");
            return;
        }

        String memberName = selectedMember == null ? nameField.getText() : selectedMember.getName();
        if (!AlertDialog.showConfirm(
                "刪除信眾",
                "確定要刪除電腦編號 " + Util.stringFormat(memberId) +
                        (Util.isBlank(memberName) ? "" : "（" + memberName + "）") + "？"
        )) {
            return;
        }

        try {
            if (!lightService.deleteById(memberId)) {
                AlertDialog.showWarning("信眾點燈", "找不到可刪除的信眾資料");
                return;
            }
            AlertDialog.showInfo("信眾點燈", "刪除信眾成功");
            onClearField();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onPreviousMember() {
        moveMemberSelection(-1);
    }

    @FXML
    public void onNextMember() {
        moveMemberSelection(1);
    }

    @FXML
    public void onSave() {
        if (warnIfDonationEditing()) {
            return;
        }

        if (!validateForm()) {
            return;
        }

        Integer id = null;

        if (!idField.getText().isEmpty()) {
            id = Integer.parseInt(idField.getText());
        }

        LightMember member = new LightMember(
                id,
                nameField.getText(),
                phoneField.getText(),
                cityBox.getValue(),
                AreaUtil.getDistrictName(distBox.getValue()),
                addressField.getText(),
                zipCodeField.getText(),
                normalizeRocDate(birthSunField.getText()),
                normalizeRocDate(birthMoonField.getText()),
                Util.parseInteger(ageField.getText()),
                zodiacField.getText(),
                yearCycleField.getText(),
                hourField.getText(),
                memberNoteField.getText(),
                contactField.getText(),
                idNumberField.getText(),
                Util.parseInteger(sortField.getText()),
                null,
                null,
                mailBox.getValue(),
                genderBox.getValue(),
                null,
                null,
                null,
                null,
                null,
                null
        );

        boolean deceased = deceasedCheckBox != null && deceasedCheckBox.isSelected();
        member.setIsDeleted(deceased ? 2 : 0);
        member.setDeletedAt(deceased ? Util.nowUtc() : null);

        try {
            // 判斷新增或修改
            if (id == null || !lightService.exists(id)) {
                lightService.save(member);
                AlertDialog.showInfo("信眾點燈", "新增信眾成功");
            } else {
                lightService.update(member);
                AlertDialog.showInfo("信眾點燈", "修改信眾成功");
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        resetUI();
        setAddMode(false);
    }

    private void resetUI() {
        clearForm((memberInputGrid));

        memberTable.setItems(FXCollections.observableArrayList());
        memberPageBar.setTotalCount(0);
        memberTable.getSelectionModel().clearSelection();

        donationTable.setItems(FXCollections.observableArrayList());
        donationPageBar.setTotalCount(0);
    }

    @FXML
    public void onClearField() {
        if (warnIfDonationEditing()) {
            return;
        }

        clearForm(memberInputGrid);
        clearForm(donateInputGrid);
        clearAllErrors();
        clearDonationErrors();
        allMember.clear();
        referenceMember = null;
        memberTable.getItems().clear();
        memberTable.getSelectionModel().clearSelection();
        donationTable.getItems().clear();
        donationTable.getSelectionModel().clearSelection();
        memberPageBar.setTotalCount(0);
        donationPageBar.setTotalCount(0);
        setAddMode(false);
        setDonationMode(DonationMode.BROWSE);
        setDonationAvailable(false);
    }

    @FXML
    public void onOpenKeypad(ActionEvent event) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("number-keypad.fxml")
        );

        Parent root = loader.load();

        NumberKeypadController controller = loader.getController();

        Button source = (Button) event.getSource();
        String targetId = (String) source.getUserData();
        // 回傳值
        controller.setOnConfirm(value -> {
            TextField target = null;
            switch (targetId) {
                case "txtPhone":
                    target = phoneField;
                    break;
                case "txtAmount":
                    target = amountField;
                    break;
            }
            openKeypad(target, value);
        });

        Stage stage = new Stage();
        stage.setTitle("數字輸入器");
        stage.setScene(new Scene(root));
        stage.initModality(Modality.APPLICATION_MODAL);

        stage.showAndWait();
    }

    @FXML
    public void onOpenHourPicker() throws IOException {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("hour-picker.fxml")
        );

        Parent root = loader.load();

        HourPickerController controller = loader.getController();

        controller.setOnSelected(item -> {
            hourField.setText(item.getName());
            // 使用者重新指定時辰時，依早子／晚子規則重新換算農曆生日。
            if (!Util.isBlank(birthSunField.getText())) {
                birthMoonField.clear();
            }
            refreshBirthDerivedFields(true);
        });

        Stage stage = new Stage();
        stage.setTitle("時辰");
        stage.setScene(new Scene(root));
        stage.initModality(Modality.APPLICATION_MODAL);

        stage.showAndWait();
    }

    @FXML
    public void onOpenWordInfo() throws IOException {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("word-info.fxml")
        );

        Parent root = loader.load();
        WordInfoController controller = loader.getController();
        controller.setOnSelected(value -> nameField.appendText(value));

        Stage stage = new Stage();
        stage.setTitle("造字資訊");
        stage.setScene(new Scene(root));
        stage.initModality(Modality.APPLICATION_MODAL);

        stage.showAndWait();

    }

    public void onOpenAddressPicker() throws IOException {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("address-picker.fxml")
        );

        Parent root = loader.load();

        AddressPickerController controller = loader.getController();
        controller.setAddressRepository(addressRepository);
        controller.setInitialValues(
                zipCodeField.getText(),
                AreaUtil.normalizeCityName(cityBox.getValue()),
                AreaUtil.normalizeDistrictName(distBox.getValue()),
                addressField.getText()
        );
        controller.setOnConfirm(result -> {
            zipCodeField.setText(result.zipCode());
            addressField.setText(result.address());
        });

        Stage stage = new Stage();
        stage.setTitle("路名選取");
        stage.setScene(new Scene(root));
        stage.initModality(Modality.APPLICATION_MODAL);

        stage.showAndWait();
    }

    @FXML
    public void onOpenBatchMemberUpdate() throws IOException {
        if (!canOpenBatchMemberUpdate()) {
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("batch-member-update.fxml"));
        Parent root = loader.load();
        BatchMemberUpdateController controller = loader.getController();
        controller.setData(
                currentQueriedMembers(),
                currentReferenceMember(),
                this::applyMemberBatchUpdate
        );
        showOwnedModal(root, "整批修改", 900, 540);
    }

    @FXML
    public void onOpenSelectedMemberUpdate() throws IOException {
        if (!canOpenBatchMemberUpdate()) {
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("member-contact-update.fxml"));
        Parent root = loader.load();
        MemberContactUpdateController controller = loader.getController();
        controller.setData(
                currentQueriedMembers(),
                currentReferenceMember(),
                this::applyMemberBatchUpdate
        );
        showOwnedModal(root, "家屬資訊", 1120, 700);
    }

    @FXML
    public void onDonationAddMode() {
        if (!hasSelectedMember()) {
            return;
        }
        clearForm(donateInputGrid);
        donateDateField.setValue(LocalDate.now());
        setDonationMode(DonationMode.ADD);
        donateTypeField.requestFocus();
        donateTypeField.show();
    }

    @FXML
    public void onDonationEditMode() {
        Donation selectedDonation = donationTable.getSelectionModel().getSelectedItem();
        if (selectedDonation == null) {
            AlertDialog.showInfo("信眾點燈", "請先選擇要修改的捐款資料");
            return;
        }
        setDonationData(selectedDonation);
        setDonationMode(DonationMode.EDIT);
    }

    @FXML
    public void onDonationConfirm() {
        if (donationMode == DonationMode.ADD) {
            onDonationAdd();
        } else if (donationMode == DonationMode.EDIT) {
            onDonationUpdate();
        }
    }

    @FXML
    public void onDonationCancel() {
        clearForm(donateInputGrid);
        clearDonationErrors();
        setDonationMode(DonationMode.BROWSE);
    }

    @FXML
    public void onDonationDelete() {
        if (donationMode != DonationMode.BROWSE) {
            warnIfDonationEditing();
            return;
        }

        Donation selectedDonation = donationTable.getSelectionModel().getSelectedItem();
        if (selectedDonation == null || selectedDonation.getId() == null) {
            AlertDialog.showWarning("信眾點燈", "請先選擇要刪除的捐款資料");
            return;
        }

        DictionaryItem selectedReason = selectDonationReason(
                "選擇刪除原因",
                SQLiteDictionaryRepository.TYPE_DELETE_REASON
        );
        if (selectedReason == null) {
            return;
        }

        String receiptText = Util.isBlank(selectedDonation.getReceiptNo())
                ? "這筆捐款資料"
                : "收據編號 " + selectedDonation.getReceiptNo();
        if (!AlertDialog.showConfirm(
                "刪除捐款",
                "確定要刪除" + receiptText + "？\n刪除原因：" + selectedReason.getName()
        )) {
            return;
        }

        try {
            if (!donationService.deleteById(selectedDonation.getId(), selectedReason.getName())) {
                AlertDialog.showWarning("信眾點燈", "找不到可刪除的捐款資料");
                return;
            }
            clearForm(donateInputGrid);
            clearDonationErrors();
            executeDonationSearch();
            AlertDialog.showInfo("信眾點燈", "刪除捐款資料成功");
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onDonationSupplement() {
        if (donationMode != DonationMode.BROWSE) {
            warnIfDonationEditing();
            return;
        }

        Donation selectedDonation = donationTable.getSelectionModel().getSelectedItem();
        if (selectedDonation == null || selectedDonation.getId() == null) {
            AlertDialog.showWarning("信眾點燈", "請先選擇要補據的捐款資料");
            return;
        }

        LocalDate confirmedDonateDate = showDonationDateDialog(
                "補登作業",
                "請確認補登捐款日期",
                parseDate(selectedDonation.getDonateDate())
        );
        if (confirmedDonateDate == null) {
            return;
        }

        DonationSupplementInput supplementInput = showDonationSupplementDialog(selectedDonation);
        if (supplementInput == null) {
            return;
        }

        try {
            LocalDate originalDonateDate = parseDate(selectedDonation.getDonateDate());
            if (!Objects.equals(originalDonateDate, confirmedDonateDate)) {
                selectedDonation.setDonateDate(dateFormatter.format(confirmedDonateDate));
                donationService.update(selectedDonation);
                donationTable.refresh();
            }
            if (!donationService.supplementReceipt(
                    selectedDonation.getId(),
                    supplementInput.reason().getName(),
                    supplementInput.receiptNo()
            )) {
                AlertDialog.showWarning("信眾點燈", "找不到可補據的捐款資料");
                return;
            }
            AlertDialog.showInfo("信眾點燈", "補據記錄建立成功");
            promptAndPrintDonationReceipt(
                    selectedDonation,
                    LocalDate.now().toString(),
                    supplementInput.receiptNo(),
                    true
            );
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void promptAndPrintDonationReceipt(
            Donation donation,
            String receiptDate,
            String receiptNo,
            boolean isSupplement
    ) {
        if (!PrintPreferences.isReceiptEnabled()) {
            return;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "是否要列印收據？", ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle("列印收據");
        alert.setHeaderText(null);
        if (donationTable.getScene() != null && donationTable.getScene().getWindow() != null) {
            alert.initOwner(donationTable.getScene().getWindow());
        }
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return;
        }

        LightMember member = memberTable.getSelectionModel().getSelectedItem();
        if (member == null) {
            member = referenceMember;
        }
        String directorName = loadDirectorName();
        String operatorName = AuthSession.getCurrentOperatorName();
        List<? extends javafx.scene.layout.Region> pages = DonationReceiptReportBuilder.buildReceiptPages(
                member,
                donation,
                receiptDate,
                receiptNo,
                isSupplement,
                directorName,
                operatorName
        );
        PrintPreview.show(
                donationTable.getScene() == null ? null : donationTable.getScene().getWindow(),
                "列印收據",
                pages
        );
    }

    private String loadDirectorName() {
        try {
            SQLiteSystemSettingsRepository settingsRepo =
                    new SQLiteSystemSettingsRepository(SQLiteDatabaseManager.getInstance());
            settingsRepo.createTable();
            return settingsRepo.findByGroup("GENERAL").getOrDefault("director", "");
        } catch (SQLException e) {
            return "";
        }
    }

    private LocalDate showDonationDateDialog(String dialogTitle, String promptText, LocalDate initialDate) {
        Dialog<LocalDate> dialog = new Dialog<>();
        dialog.setTitle(dialogTitle);
        dialog.setHeaderText(null);
        if (donationTable.getScene() != null && donationTable.getScene().getWindow() != null) {
            dialog.initOwner(donationTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
        }

        ButtonType confirmButton = new ButtonType("確定", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmButton, ButtonType.CANCEL);

        Label promptLabel = new Label(promptText);
        promptLabel.setStyle("-fx-text-fill: #2547c7; -fx-font-size: 15px;");

        TextField dateField = new TextField(initialDate == null ? "" : Util.convertToDbDateString(initialDate));
        dateField.setPromptText("例如：115.12.08");
        dateField.setPrefWidth(130);

        DatePicker calendarPicker = new DatePicker(initialDate);
        calendarPicker.setPrefWidth(32);
        calendarPicker.setMinWidth(32);
        calendarPicker.setMaxWidth(32);
        calendarPicker.setFocusTraversable(false);
        calendarPicker.setOnShowing(event -> {
            LocalDate typed = parseDate(dateField.getText());
            if (typed != null) {
                calendarPicker.setValue(typed);
            }
        });
        calendarPicker.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                dateField.setText(Util.convertToDbDateString(newVal));
            }
        });

        HBox dateInputBox = new HBox(2, dateField, calendarPicker);
        dateInputBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        HBox row = new HBox(10, new Label("捐款日期"), dateInputBox);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        VBox content = new VBox(14, promptLabel, row);
        content.setPadding(new Insets(18, 24, 12, 24));
        content.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        dialog.getDialogPane().setContent(content);

        Node cancelNode = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelNode != null) {
            cancelNode.setVisible(false);
            cancelNode.setManaged(false);
        }

        Node confirmNode = dialog.getDialogPane().lookupButton(confirmButton);
        Runnable updateConfirmDisabled = () ->
                confirmNode.setDisable(parseDate(dateField.getText()) == null);
        dateField.textProperty().addListener((obs, oldVal, newVal) -> updateConfirmDisabled.run());
        updateConfirmDisabled.run();

        dialog.setResultConverter(button -> button == confirmButton ? parseDate(dateField.getText()) : null);
        Platform.runLater(dateField::requestFocus);
        return dialog.showAndWait().orElse(null);
    }

    private DonationSupplementInput showDonationSupplementDialog(Donation donation) {
        List<DictionaryItem> reasons;
        try {
            reasons = dictionaryRepository.findEnabledItemsByItemType(SQLiteDictionaryRepository.TYPE_SUPPLEMENT_REASON);
        } catch (SQLException e) {
            throw new RuntimeException("讀取補據原因詞彙失敗", e);
        }
        if (reasons.isEmpty()) {
            AlertDialog.showWarning("補據捐款", "詞彙設定中目前沒有可選擇的補據原因");
            return null;
        }

        Dialog<DonationSupplementInput> dialog = new Dialog<>();
        dialog.setTitle("補據捐款");
        dialog.setHeaderText(null);
        if (donationTable.getScene() != null) {
            dialog.initOwner(donationTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
        }

        ButtonType confirmButton = new ButtonType("確定", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmButton, cancelButton);

        TextField originalReceiptField = new TextField(
                Util.isBlank(donation.getReceiptNo()) ? "（無）" : donation.getReceiptNo()
        );
        originalReceiptField.setEditable(false);

        ComboBox<DictionaryItem> reasonBox = new ComboBox<>(FXCollections.observableArrayList(reasons));
        reasonBox.setPromptText("請選擇補據原因");
        reasonBox.setMaxWidth(Double.MAX_VALUE);
        reasonBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(DictionaryItem item) {
                if (item == null) {
                    return "";
                }
                String code = Util.isBlank(item.getCode()) ? "" : item.getCode() + " - ";
                return code + item.getName();
            }

            @Override
            public DictionaryItem fromString(String value) {
                return null;
            }
        });

        TextField supplementReceiptField = new TextField();
        supplementReceiptField.setPromptText("請輸入補據收據編號");

        GridPane content = new GridPane();
        content.setHgap(12);
        content.setVgap(12);
        content.setPadding(new Insets(16));
        content.addRow(0, new Label("原收據編號"), originalReceiptField);
        content.addRow(1, new Label("補據原因"), reasonBox);
        content.addRow(2, new Label("補據收據編號"), supplementReceiptField);
        content.setPrefWidth(520);
        dialog.getDialogPane().setContent(content);

        Node confirmNode = dialog.getDialogPane().lookupButton(confirmButton);
        confirmNode.getStyleClass().add("btn-purple");
        Runnable updateConfirmState = () -> confirmNode.setDisable(
                reasonBox.getValue() == null || supplementReceiptField.getText().trim().isEmpty()
        );
        reasonBox.valueProperty().addListener((observable, oldValue, newValue) -> updateConfirmState.run());
        supplementReceiptField.textProperty().addListener(
                (observable, oldValue, newValue) -> updateConfirmState.run()
        );
        updateConfirmState.run();

        var styleResource = getClass().getResource("style.css");
        if (styleResource != null) {
            dialog.getDialogPane().getStylesheets().add(styleResource.toExternalForm());
        }
        dialog.setResultConverter(button -> button == confirmButton
                ? new DonationSupplementInput(reasonBox.getValue(), supplementReceiptField.getText().trim())
                : null
        );
        Platform.runLater(reasonBox::requestFocus);
        return dialog.showAndWait().orElse(null);
    }

    private DictionaryItem selectDonationReason(String title, String dictionaryType) {
        try {
            List<DictionaryItem> reasons = dictionaryRepository.findEnabledItemsByItemType(dictionaryType);
            if (reasons.isEmpty()) {
                AlertDialog.showWarning(title, "詞彙設定中目前沒有可選擇的原因");
                return null;
            }
            return showQuickSelection(
                    title,
                    reasons,
                    item -> {
                        String code = Util.isBlank(item.getCode()) ? "" : item.getCode() + " - ";
                        return code + item.getName();
                    }
            );
        } catch (SQLException e) {
            throw new RuntimeException("讀取原因詞彙失敗", e);
        }
    }

    public void onDonationAdd() {
        boolean hasId = true;
        String id = idField.getText();
        if (Util.isEmpty(id)) {
            hasId = false;
        } else {
            try {
                if(!lightService.exists(Util.parseInteger(id))) {
                    hasId = false;
                }
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
        }
        if (!hasId) {
            AlertDialog.showError(null, "無此信眾的電腦編號");
            return;
        }

        if (!validateDonationForm()) {
            return;
        }

        LocalDate confirmedDate = showDonationDateDialog(
                "新增作業",
                "請確認新增捐款日期",
                donateDateField.getValue()
        );
        if (confirmedDate == null) {
            return;
        }
        donateDateField.setValue(confirmedDate);

        Donation donation = new Donation(
                null,
                Util.parseInteger(Util.stringReplaceZero(id)),
                receiptNoField.getText(),
                donateDateField.getValue().format(dateFormatter),
                extraNoField.getText(),
                Util.parseInteger(amountField.getText()),
                summaryField.getText(),
                donateNoteField.getText(),
                otherNoteField.getText(),
                donorNoField.getText(),
                lightNoField.getText(),
                Util.parseInteger(shouldPayField.getText()),
                String.valueOf(donateTypeField.getValue().getId()),
                AuthSession.getCurrentOperatorName(),
                null,
                null,
                null,
                null,
                null,
                null
        );

        try {
            Donation newDonation = donationService.save(donation);
            AlertDialog.showInfo("信眾點燈", "新增捐款作業成功");
            donationTable.getItems().add(0, newDonation);
            donationPageBar.setTotalCount(donationTable.getItems().size());
            donationPageBar.setCurrentIndex(0);
            selectTableRow(donationTable, 0);
            setDonationMode(DonationMode.BROWSE);
            promptAndPrintDonationReceipt(
                    newDonation,
                    newDonation.getDonateDate(),
                    newDonation.getReceiptNo(),
                    false
            );
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        clearForm(donateInputGrid);
    }

    private void onDonationUpdate() {
        Donation selectedDonation = donationTable.getSelectionModel().getSelectedItem();
        if (selectedDonation == null) {
            AlertDialog.showInfo("信眾點燈", "請先選擇要修改的捐款資料");
            return;
        }
        if (!validateDonationForm()) {
            return;
        }

        selectedDonation.setDonateType(String.valueOf(donateTypeField.getValue().getId()));
        selectedDonation.setReceiptNo(receiptNoField.getText());
        selectedDonation.setDonateDate(donateDateField.getValue().format(dateFormatter));
        selectedDonation.setExtraNo(extraNoField.getText());
        selectedDonation.setAmount(Util.parseInteger(amountField.getText()));
        selectedDonation.setSummary(summaryField.getText());
        selectedDonation.setDonateNote(donateNoteField.getText());
        selectedDonation.setOtherNote(otherNoteField.getText());
        selectedDonation.setDonorNo(donorNoField.getText());
        selectedDonation.setLightNo(lightNoField.getText());
        selectedDonation.setShouldPay(Util.parseInteger(shouldPayField.getText()));

        try {
            donationService.update(selectedDonation);
            AlertDialog.showInfo("信眾點燈", "修改捐款作業成功");
            donationTable.refresh();
            setDonationMode(DonationMode.BROWSE);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onSplitChange() {
        if (isSplitMember) {
            isSplitMember = false;
            splitPane.setDividerPositions(0.0);
            splitPane.requestLayout();
            donationTable.refresh();
        } else {
            isSplitMember = true;
            splitPane.setDividerPositions(0.85);
            splitPane.requestLayout();
            memberTable.refresh();
        }
        updateToggleButtonStyle();
    }

    private void executeMemberSearch() {
        String id = idField.getText();
        String name = nameField.getText();
        String phone = phoneField.getText();
        try {
            List<LightMember> matches = lightService.search(id, name, phone).stream()
                    .filter(member -> !isBlankReservedMember(member))
                    .toList();
            if (matches.isEmpty()) {
                memberTable.getItems().clear();
                memberPageBar.setTotalCount(0);
                donationTable.getItems().clear();
                donationPageBar.setTotalCount(0);
                AlertDialog.showInfo("信眾點燈", "查無信眾資料");
                return;
            }

            LightMember member = matches.size() == 1 ? matches.get(0) : showMemberSelection(matches);
            if (member == null) {
                clearSearchResultPreservingCriteria(id, name, phone);
                AlertDialog.showInfo("信眾點燈", "尚未選擇信眾資料，本次查詢已取消");
                return;
            }
            referenceMember = member;
            setMemberData(member);
            setAddMode(false);

            // 查到資料後，再以地址帶出同戶家屬(含查詢的人)與捐款資料
            allMember.clear();
            String keyword = member.getAddress();
            int total;
            if (Util.isBlank(keyword)) {
                allMember = new ArrayList<>(List.of(member));
                total = 1;
            } else {
                total = lightService.getMemberCount(keyword);
                allMember = lightService.findAllHouse(keyword, Math.max(total, 1), 0);
            }

            memberTable.setItems(Util.toObservableList(allMember));
            memberPageBar.setTotalCount(total);
            int selectedIndex = findMemberIndex(member.getId());
            memberPageBar.setCurrentIndex(selectedIndex);
            selectTableRow(memberTable, selectedIndex);

            memberTable.refresh();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void clearSearchResultPreservingCriteria(String id, String name, String phone) {
        clearForm(memberInputGrid);
        clearForm(donateInputGrid);
        clearAllErrors();
        clearDonationErrors();

        idField.setText(id);
        nameField.setText(name);
        phoneField.setText(phone);

        allMember.clear();
        referenceMember = null;
        memberTable.getItems().clear();
        memberTable.getSelectionModel().clearSelection();
        memberPageBar.setTotalCount(0);
        donationTable.getItems().clear();
        donationTable.getSelectionModel().clearSelection();
        donationPageBar.setTotalCount(0);
        setAddMode(false);
        setDonationMode(DonationMode.BROWSE);
        setDonationAvailable(false);
    }

    private int findMemberIndex(Integer memberId) {
        for (int index = 0; index < allMember.size(); index++) {
            if (Objects.equals(memberId, allMember.get(index).getId())) {
                return index;
            }
        }
        return 0;
    }

    private LightMember showMemberSelection(List<LightMember> matches) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("member-selection.fxml"));
            Parent root = loader.load();
            MemberSelectionController controller = loader.getController();
            controller.setMembers(matches);

            Stage stage = new Stage();
            stage.setTitle("選擇信眾");
            stage.setScene(new Scene(root));
            stage.initOwner(memberTable.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
            stage.showAndWait();
            return controller.getSelectedMember();
        } catch (IOException e) {
            throw new RuntimeException("無法載入信眾選擇頁面", e);
        }
    }

    private boolean isBlankReservedMember(LightMember member) {
        return member != null
                && Util.isBlank(member.getName())
                && Util.isBlank(member.getPhone())
                && Util.isBlank(member.getCity())
                && Util.isBlank(member.getDist())
                && Util.isBlank(member.getAddress())
                && Util.isBlank(member.getZipCode())
                && Util.isBlank(member.getBirthDate())
                && Util.isBlank(member.getLunarBirthDate())
                && member.getAge() == null
                && Util.isBlank(member.getZodiac())
                && Util.isBlank(member.getZodiacYear())
                && Util.isBlank(member.getBirthTime())
                && Util.isBlank(member.getNote())
                && Util.isBlank(member.getContactPerson())
                && Util.isBlank(member.getIdNumber())
                && member.getSortOrder() == null
                && member.getDing() == null
                && member.getKou() == null
                && Util.isBlank(member.getIsMail())
                && Util.isBlank(member.getGender());
    }

    private void executeDonationSearch() throws SQLException {
        /**
         * 捐款資料
         */
        LightMember selectedMember = memberTable.getSelectionModel().getSelectedItem();
        if (selectedMember == null || selectedMember.getId() == null) {
            clearDonationTable();
            setDonationAvailable(false);
            return;
        }

        List<Integer> memberIds = List.of(selectedMember.getId());

        int dTotal = donationService.getDonationCount(memberIds);
        List<Donation> donations = donationService.findByMemberIds(memberIds, Math.max(dTotal, 1), 0);
        donationTable.setItems(Util.toObservableList(donations));
        donationPageBar.setTotalCount(dTotal);
        donationPageBar.setCurrentIndex(0);
        selectTableRow(donationTable, 0);
        setDonationAvailable(true);

        donationTable.refresh();
    }

    private void clearDonationTable() {
        donationTable.getItems().clear();
        donationTable.getSelectionModel().clearSelection();
        donationPageBar.setTotalCount(0);
    }

    private <T> void selectTableRow(TableView<T> tableView, int index) {
        if (tableView.getItems().isEmpty()) {
            tableView.getSelectionModel().clearSelection();
            if (tableView == memberTable) {
                updateMemberNavigationButtons();
            }
            return;
        }

        int safeIndex = Math.max(0, Math.min(index, tableView.getItems().size() - 1));
        tableView.getSelectionModel().select(safeIndex);
        tableView.scrollTo(safeIndex);
        if (tableView == memberTable) {
            memberPageBar.setCurrentIndex(safeIndex);
            updateMemberNavigationButtons();
        }
    }

    private void moveMemberSelection(int offset) {
        if (warnIfDonationEditing()) {
            return;
        }

        LightMember currentMember = memberTable.getSelectionModel().getSelectedItem();
        if (currentMember == null) {
            currentMember = referenceMember;
        }
        if (currentMember == null || currentMember.getId() == null) return;

        try {
            var adjacent = lightService.findAdjacentById(currentMember.getId(), offset);
            if (adjacent.isEmpty()) return;

            LightMember target = adjacent.get();
            int total;
            List<LightMember> household;
            if (Util.isBlank(target.getAddress())) {
                household = new ArrayList<>(List.of(target));
                total = 1;
            } else {
                total = lightService.getMemberCount(target.getAddress());
                household = lightService.findAllHouse(target.getAddress(), Math.max(total, 1), 0);
            }
            allMember.clear();
            allMember.addAll(household);
            referenceMember = target;
            memberTable.setItems(Util.toObservableList(allMember));
            memberPageBar.setTotalCount(total);
            int targetIndex = findMemberIndex(target.getId());
            memberPageBar.setCurrentIndex(targetIndex);
            selectTableRow(memberTable, targetIndex);
            memberTable.refresh();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void updateMemberNavigationButtons() {
        if (prevButton == null || nextButton == null) {
            return;
        }
        LightMember selected = memberTable.getSelectionModel().getSelectedItem();
        if (selected == null) selected = referenceMember;
        if (selected == null || selected.getId() == null) {
            prevButton.setDisable(true);
            nextButton.setDisable(true);
            return;
        }
        try {
            prevButton.setDisable(lightService.findAdjacentById(selected.getId(), -1).isEmpty());
            nextButton.setDisable(lightService.findAdjacentById(selected.getId(), 1).isEmpty());
        } catch (SQLException e) {
            prevButton.setDisable(false);
            nextButton.setDisable(false);
        }
    }

    // 設置上方信眾資料
    private void setMemberData(LightMember member) {
        idField.setText(Util.stringFormat(member.getId()));
        loadingMemberData = true;
        try {
            nameField.setText(member.getName());
            genderBox.setValue(member.getGender());
            if (deceasedCheckBox != null) {
                deceasedCheckBox.setSelected(Integer.valueOf(2).equals(member.getIsDeleted()));
            }
            phoneField.setText(member.getPhone());
            String city = AreaUtil.resolveCityName(member.getCity());
            if (city.isBlank()) {
                city = AreaUtil.findCityFromAddress(member.getAddress());
            }
            String district = member.getDist();
            if (district == null || district.isBlank()) {
                district = AreaUtil.findDistrictFromAddress(city, member.getAddress());
            }
            cityBox.setValue(city);
            if (!city.isBlank()) {
                String areaText = AreaUtil.findAreaText(city, district);
                distBox.setValue(areaText != null ? areaText : district);
            }
            zipCodeField.setText(member.getZipCode());
            addressField.setText(member.getAddress());
            mailBox.setValue(member.getIsMail());
            birthSunField.setText(normalizeRocDate(member.getBirthDate()));
            birthMoonField.setText(normalizeRocDate(member.getLunarBirthDate()));
            hourField.setText(member.getBirthTime());
            ageField.setText(member.getAge() == null ? "" : String.valueOf(member.getAge()));
            zodiacField.setText(member.getZodiac());
            yearCycleField.setText(member.getZodiacYear());
            memberNoteField.setText(member.getNote());
            contactField.setText(member.getContactPerson());
            idNumberField.setText(member.getIdNumber());
            sortField.setText(member.getSortOrder() == null ? "" : String.valueOf(member.getSortOrder()));
        } finally {
            loadingMemberData = false;
        }
        refreshBirthDerivedFields(true);
        refreshHouseholdCounts(member.getAddress());
    }

    private void refreshBirthDerivedFields(boolean populateMissingLunarDate) {
        LightMember member = new LightMember();
        member.setBirthDate(birthSunField.getText());
        member.setLunarBirthDate(birthMoonField.getText());
        member.setBirthTime(hourField.getText());
        if (populateMissingLunarDate) {
            MemberCalendar.populateMissingLunarBirthDate(member);
            if (!Util.isBlank(member.getLunarBirthDate())) {
                birthMoonField.setText(member.getLunarBirthDate());
            }
        }
        MemberCalendar.populateDerivedFields(member);
        ageField.setText(member.getAge() == null ? "" : String.valueOf(member.getAge()));
        zodiacField.setText(member.getZodiac() == null ? "" : member.getZodiac());
        yearCycleField.setText(member.getZodiacYear() == null ? "" : member.getZodiacYear());
    }

    private void refreshHouseholdCounts(String address) {
        try {
            LightMemberService.HouseholdCount count = lightService.calculateHouseholdCount(address);
            aField.setText(String.valueOf(count.ding()));
            bField.setText(String.valueOf(count.kou()));
        } catch (SQLException e) {
            aField.clear();
            bField.clear();
        }
    }

    private void setDonationData(Donation donation) {
        selectDonationCategory(donation.getDonateType());
        receiptNoField.setText(donation.getReceiptNo());
        donateDateField.setValue(parseDonationDate(donation.getDonateDate()));
        extraNoField.setText(donation.getExtraNo());
        amountField.setText(donation.getAmount() == null ? "" : String.valueOf(donation.getAmount()));
        summaryField.setText(donation.getSummary());
        donateNoteField.setText(donation.getDonateNote());
        otherNoteField.setText(donation.getOtherNote());
        donorNoField.setText(donation.getDonorNo());
        lightNoField.setText(donation.getLightNo());
        shouldPayField.setText(donation.getShouldPay() == null ? "" : String.valueOf(donation.getShouldPay()));
    }

    private void openKeypad(TextField target, String value) {
        if (target == null) return;
        target.setText(value);
    }

    private void setAddMode(boolean addMode) {
        this.addMode = addMode;
        if (addMode) {
            setDonationAvailable(false);
        }

        saveButton.getStyleClass().removeAll("btn-purple", "btn-save-active");
        saveButton.getStyleClass().add(addMode ? "btn-save-active" : "btn-purple");
    }

    private boolean hasSelectedMember() {
        return !Util.isEmpty(idField.getText()) && !memberTable.getItems().isEmpty();
    }

    private boolean warnIfDonationEditing() {
        if (donationMode == DonationMode.BROWSE) {
            return false;
        }

        AlertDialog.showWarning("信眾點燈", "捐款作業進行中，請先取消，才能操作其他功能！");
        return true;
    }

    private void setDonationAvailable(boolean available) {
        donationPrimaryButton.setDisable(!available);
        donationSecondaryButton.setDisable(!available);
        donationDeleteButton.setDisable(!available);
        donationSupplementButton.setDisable(!available);
        setDonationFieldsEditable(false);
    }

    private void setDonationMode(DonationMode mode) {
        donationMode = mode;
        boolean editing = mode != DonationMode.BROWSE;

        memberInputGrid.setDisable(editing);
        memberTable.setDisable(editing);
        memberPageBar.setDisable(editing);
        donationTable.setDisable(editing);
        donationPageBar.setDisable(editing);

        donationPrimaryButton.setText(editing ? "確認" : "新增");
        donationSecondaryButton.setText(editing ? "取消" : "修改");
        donationPrimaryButton.setOnAction(editing ? event -> onDonationConfirm() : event -> onDonationAddMode());
        donationSecondaryButton.setOnAction(editing ? event -> onDonationCancel() : event -> onDonationEditMode());
        donationDeleteButton.setDisable(editing || !hasSelectedMember());
        donationSupplementButton.setDisable(editing || !hasSelectedMember());

        donationPrimaryButton.getStyleClass().removeAll("btn-purple", "btn-save-active");
        donationSecondaryButton.getStyleClass().removeAll("btn-purple", "btn-save-active");
        donationPrimaryButton.getStyleClass().add(editing ? "btn-save-active" : "btn-purple");
        donationSecondaryButton.getStyleClass().add(editing ? "btn-save-active" : "btn-purple");

        setDonationFieldsEditable(editing);
        if (mode == DonationMode.ADD) {
            receiptNoField.setDisable(true);
            donateDateField.setDisable(true);
            donorNoField.setDisable(true);
            lightNoField.setDisable(true);
        } else if (mode == DonationMode.EDIT) {
            donateTypeField.setDisable(true);
            receiptNoField.setDisable(true);
            extraNoField.setDisable(true);
            donorNoField.setDisable(true);
            lightNoField.setDisable(true);
            shouldPayField.setDisable(true);
        }
    }

    private void setDonationFieldsEditable(boolean editable) {
        donateTypeField.setDisable(!editable);
        receiptNoField.setDisable(!editable);
        donateDateField.setDisable(!editable);
        extraNoField.setDisable(!editable);
        amountField.setDisable(!editable);
        summaryField.setDisable(!editable);
        donateNoteField.setDisable(!editable);
        otherNoteField.setDisable(!editable);
        donorNoField.setDisable(!editable);
        lightNoField.setDisable(!editable);
        shouldPayField.setDisable(!editable);
        setDisableIfPresent(amountKeypadButton, !editable);
        setDisableIfPresent(summaryPhraseButton, !editable);
        setDisableIfPresent(familyPhraseButton, !editable);
    }

    private void setDisableIfPresent(Button button, boolean disabled) {
        if (button != null) {
            button.setDisable(disabled);
        }
    }

    @FXML
    private void onDonationAuxiliaryAction(ActionEvent event) {
        if (event.getSource() == summaryPhraseButton) {
            selectDonationSummary();
        } else if (event.getSource() == familyPhraseButton) {
            selectDonationFamilyMember();
        }
    }

    private void selectDonationSummary() {
        try {
            DictionaryItem category = donateTypeField.getValue();
            List<DictionaryItem> summaries = category == null
                    ? List.of()
                    : dictionaryRepository.findEnabledChildren(category.getId());
            if (summaries.isEmpty()) {
                AlertDialog.showInfo("款項摘要", "目前沒有可選擇的款項摘要");
                return;
            }

            DictionaryItem selected = showQuickSelection(
                    "選擇款項摘要",
                    summaries,
                    item -> {
                        String code = Util.isBlank(item.getCode()) ? "" : item.getCode() + " - ";
                        String description = Util.isBlank(item.getDescription())
                                ? ""
                                : "　" + item.getDescription();
                        return code + item.getName() + description;
                    }
            );
            if (selected != null) {
                summaryField.setText(selected.getName());
                summaryField.requestFocus();
                summaryField.positionCaret(summaryField.getText().length());
            }
        } catch (SQLException e) {
            throw new RuntimeException("讀取款項摘要失敗", e);
        }
    }

    private void selectDonationFamilyMember() {
        LightMember currentMember = memberTable.getSelectionModel().getSelectedItem();
        LinkedHashMap<Integer, LightMember> familyById = new LinkedHashMap<>();
        if (currentMember != null && currentMember.getId() != null && !Util.isBlank(currentMember.getName())) {
            familyById.put(currentMember.getId(), currentMember);
        }
        for (LightMember member : allMember) {
            if (member != null && member.getId() != null && !Util.isBlank(member.getName())) {
                familyById.putIfAbsent(member.getId(), member);
            }
        }
        if (familyById.isEmpty()) {
            AlertDialog.showInfo("家屬", "目前沒有可選擇的家屬資料");
            return;
        }

        LightMember selected = showQuickSelection(
                "選擇家屬",
                new ArrayList<>(familyById.values()),
                member -> Util.stringFormat(member.getId()) + " - " + member.getName()
        );
        if (selected != null) {
            donateNoteField.setText(selected.getName());
            donateNoteField.requestFocus();
            donateNoteField.positionCaret(donateNoteField.getText().length());
        }
    }

    private <T> T showQuickSelection(String title, List<T> items, Function<T, String> displayText) {
        ListView<T> listView = new ListView<>(FXCollections.observableArrayList(items));
        listView.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : displayText.apply(item));
            }
        });

        Button confirmButton = new Button("確定");
        Button cancelButton = new Button("取消");
        confirmButton.setDisable(true);
        confirmButton.getStyleClass().add("btn-purple");
        listView.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldValue, newValue) -> confirmButton.setDisable(newValue == null)
        );

        HBox buttonBar = new HBox(10, confirmButton, cancelButton);
        buttonBar.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        VBox root = new VBox(10, listView, buttonBar);
        root.setPadding(new Insets(12));
        VBox.setVgrow(listView, javafx.scene.layout.Priority.ALWAYS);

        Stage stage = new Stage();
        stage.setTitle(title);
        Scene scene = new Scene(root, 480, 460);
        var styleResource = getClass().getResource("style.css");
        if (styleResource != null) {
            scene.getStylesheets().add(styleResource.toExternalForm());
        }
        stage.setScene(scene);
        if (donationTable.getScene() != null) {
            stage.initOwner(donationTable.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
        } else {
            stage.initModality(Modality.APPLICATION_MODAL);
        }

        List<T> selectedResult = new ArrayList<>(1);
        Runnable confirmSelection = () -> {
            T selected = listView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                selectedResult.add(selected);
                stage.close();
            }
        };
        confirmButton.setOnAction(event -> confirmSelection.run());
        cancelButton.setOnAction(event -> stage.close());
        listView.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                confirmSelection.run();
            }
        });
        listView.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                confirmSelection.run();
            }
        });

        stage.showAndWait();
        return selectedResult.isEmpty() ? null : selectedResult.get(0);
    }

    private void selectDonationCategory(String categoryId) {
        if (categoryId == null || categoryId.isBlank()) {
            donateTypeField.getSelectionModel().clearSelection();
            donateTypeField.setValue(null);
            return;
        }
        String key = categoryId.trim();
        Optional<DictionaryItem> matched = donateTypeField.getItems().stream()
                .filter(category -> String.valueOf(category.getId()).equals(key)
                        || (category.getCode() != null && category.getCode().trim().equals(key)))
                .findFirst();
        if (matched.isPresent()) {
            donateTypeField.getSelectionModel().select(matched.get());
            return;
        }
        try {
            Optional<DictionaryItem> fallback = dictionaryRepository.findRootsByType("DONATION").stream()
                    .filter(category -> String.valueOf(category.getId()).equals(key)
                            || (category.getCode() != null && category.getCode().trim().equals(key)))
                    .findFirst();
            if (fallback.isPresent()) {
                donateTypeField.setValue(fallback.get());
                return;
            }
        } catch (SQLException ignored) {
        }
        donateTypeField.getSelectionModel().clearSelection();
        donateTypeField.setValue(null);
    }

    private LocalDate parseDonationDate(String value) {
        try {
            return Util.isEmpty(value) ? null : LocalDate.parse(value, dateFormatter);
        } catch (Exception e) {
            return null;
        }
    }

    public void onBlockedDuringDonation() {
        warnIfDonationEditing();
    }

    @FXML
    public void onOpenLightDataManagement() throws IOException {
        if (warnIfDonationEditing()) {
            return;
        }
        openModal("light-data-management.fxml", "信眾點燈資料管理", 1180, 670);
    }

    @FXML
    public void onOpenTotalAmount() throws IOException {
        if (warnIfDonationEditing()) {
            return;
        }
        if (!hasSavedMemberData()) {
            AlertDialog.showWarning("信眾點燈", "請先查詢基本資料！");
            return;
        }

        Integer memberId = Util.parseInteger(Util.trimLeadingZeros(idField.getText()));
        List<Donation> donations;
        try {
            donations = donationService.findByMemberId(memberId);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("total-amount.fxml"));
        Parent root = loader.load();
        TotalAmountController controller = loader.getController();
        LightMember totalMember = allMember.stream()
                .filter(member -> Objects.equals(member.getId(), memberId))
                .findFirst()
                .orElse(memberTable.getSelectionModel().getSelectedItem());
        controller.setSummary(totalMember, donations, categoryMap);
        showModal(root, "總金額", 620, 300);
    }

    @FXML
    public void onOpenHouseholdLight() throws IOException {
        if (warnIfDonationEditing()) {
            return;
        }
        if (!hasSavedMemberData()) {
            AlertDialog.showWarning("信眾點燈", "請先查詢基本資料！");
            return;
        }

        try {
            ReferenceDataSyncService.refreshDictionary(SQLiteDatabaseManager.getInstance());
        } catch (SQLException e) {
            AlertDialog.showWarning("全戶點燈", "無法重新載入雲端燈種，先使用本機資料：" + e.getMessage());
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("household-light.fxml"));
        Parent root = loader.load();
        HouseholdLightController controller = loader.getController();
        controller.setData(allMember, householdLightRepository, dictionaryRepository, donationService, getCurrentRocYear());
        showModal(root, "全戶點燈", 1220, 670);
        try {
            executeDonationSearch();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onPrintRoster() {
        if (!canOpenMemberReport()) {
            return;
        }
        List<LightMember> members = new ArrayList<>(memberTable.getItems());
        LightMember contactMember = findReportContactMember(members);
        PrintPreview.show(
                memberTable.getScene().getWindow(),
                "香客全戶明細表",
                LightReportBuilder.buildRosterPages(
                        members,
                        contactMember == null ? "" : contactMember.getPhone(),
                        contactMember == null ? "" : contactMember.getAddress()
                )
        );
    }

    @FXML
    public void onPrintDonationDetails() {
        if (!canOpenMemberReport()) {
            return;
        }

        Optional<DonationDateCriteria> criteriaResult = showDonationDateDialog();
        if (criteriaResult.isEmpty()) {
            return;
        }

        List<LightMember> members = new ArrayList<>(memberTable.getItems());
        List<Integer> memberIds = members.stream()
                .map(LightMember::getId)
                .filter(Objects::nonNull)
                .toList();
        try {
            int total = donationService.getDonationCount(memberIds);
            List<Donation> donations = donationService
                    .findByMemberIds(memberIds, Math.max(total, 1), 0)
                    .stream()
                    .filter(donation -> categoryMap.containsKey(donation.getDonateType()))
                    .filter(donation -> criteriaResult.get().matches(donation.getDonateDate()))
                    .sorted(Comparator
                            .comparing((Donation donation) -> parseDate(donation.getDonateDate()),
                                    Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(Donation::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            if (donations.isEmpty()) {
                AlertDialog.showInfo("信眾點燈", "查無明細資料");
                return;
            }

            Map<Integer, LightMember> membersById = new LinkedHashMap<>();
            for (LightMember member : members) {
                membersById.put(member.getId(), member);
            }
            LightMember contactMember = findReportContactMember(members);
            PrintPreview.show(
                    memberTable.getScene().getWindow(),
                    "捐款明細表",
                    LightReportBuilder.buildDonationDetailPages(
                            donations,
                            membersById,
                            categoryMap,
                            contactMember == null ? "" : contactMember.getPhone(),
                            contactMember == null ? "" : contactMember.getAddress()
                    )
            );
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @FXML
    public void onShowArrears() {
        if (!canOpenMemberReport()) {
            return;
        }
        AlertDialog.showInfo("欠繳資料", "目前沒有欠繳資料");
    }

    private boolean canOpenMemberReport() {
        if (warnIfDonationEditing()) {
            return false;
        }
        if (!hasSavedMemberData()) {
            AlertDialog.showWarning("信眾點燈", "請先查詢基本資料！");
            return false;
        }
        return true;
    }

    private LightMember findReportContactMember(List<LightMember> members) {
        LightMember selected = memberTable.getSelectionModel().getSelectedItem();
        if (selected != null && (!Util.isBlank(selected.getPhone()) || !Util.isBlank(selected.getAddress()))) {
            return selected;
        }
        return members.stream()
                .filter(member -> !Util.isBlank(member.getPhone()) || !Util.isBlank(member.getAddress()))
                .findFirst()
                .orElse(selected);
    }

    private Optional<DonationDateCriteria> showDonationDateDialog() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("提示");
        dialog.setHeaderText(null);
        if (memberTable.getScene() != null) {
            dialog.initOwner(memberTable.getScene().getWindow());
        }

        ButtonType confirmButton = new ButtonType("確定", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmButton, cancelButton);

        Label instruction = new Label(
                "請輸入日期\n" +
                "若要查詢當年明細，請輸入年份，例如 100\n" +
                "若要查詢全部資料，請輸入 0"
        );
        TextField dateField = new TextField(currentRocDate());
        VBox content = new VBox(14, instruction, dateField);
        content.setPadding(new Insets(12));
        content.setPrefWidth(520);
        dialog.getDialogPane().setContent(content);

        Node confirmNode = dialog.getDialogPane().lookupButton(confirmButton);
        confirmNode.addEventFilter(ActionEvent.ACTION, event -> {
            if (parseDonationDateCriteria(dateField.getText()) == null) {
                AlertDialog.showWarning("提示", "日期格式不正確，請輸入民國日期、年份或 0");
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == confirmButton ? dateField.getText() : null);
        Platform.runLater(dateField::selectAll);

        return dialog.showAndWait().map(this::parseDonationDateCriteria);
    }

    private DonationDateCriteria parseDonationDateCriteria(String input) {
        String value = input == null ? "" : input.trim();
        if ("0".equals(value)) {
            return DonationDateCriteria.allRecords();
        }
        if (value.matches("\\d{1,4}")) {
            int year = Integer.parseInt(value);
            int gregorianYear = year < 1912 ? year + 1911 : year;
            return gregorianYear >= 1912 && gregorianYear <= 3000
                    ? DonationDateCriteria.forYear(gregorianYear)
                    : null;
        }

        LocalDate date = parseDate(value);
        return date == null ? null : DonationDateCriteria.exactDate(date);
    }

    private String currentRocDate() {
        LocalDate today = LocalDate.now();
        return String.format(
                "%03d.%02d.%02d",
                today.getYear() - 1911,
                today.getMonthValue(),
                today.getDayOfMonth()
        );
    }

    private void openModal(String fxml, String title, double width, double height) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(fxml));
        Parent root = loader.load();
        showModal(root, title, width, height);
    }

    private void showModal(Parent root, String title, double width, double height) {
        Stage stage = new Stage();
        stage.setTitle(title);
        stage.setScene(new Scene(root, width, height));
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.showAndWait();
    }

    private void showOwnedModal(Parent root, String title, double width, double height) {
        Stage stage = new Stage();
        stage.setTitle(title);
        stage.setScene(new Scene(root, width, height));
        if (memberTable.getScene() != null) {
            stage.initOwner(memberTable.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
        } else {
            stage.initModality(Modality.APPLICATION_MODAL);
        }
        stage.showAndWait();
    }

    private boolean canOpenBatchMemberUpdate() {
        if (warnIfDonationEditing()) {
            return false;
        }
        if (!hasSavedMemberData() || currentQueriedMembers().isEmpty()) {
            AlertDialog.showWarning("信眾點燈", "請先查詢基本資料！");
            return false;
        }
        return true;
    }

    private List<LightMember> currentQueriedMembers() {
        return memberTable.getItems().stream()
                .filter(member -> member != null && member.getId() != null)
                .toList();
    }

    private LightMember currentReferenceMember() {
        LightMember selectedMember = memberTable.getSelectionModel().getSelectedItem();
        if (selectedMember != null) {
            return selectedMember;
        }
        if (referenceMember != null) {
            return referenceMember;
        }
        List<LightMember> members = currentQueriedMembers();
        return members.isEmpty() ? null : members.get(0);
    }

    private boolean applyMemberBatchUpdate(MemberBatchUpdateRequest request) {
        try {
            int updatedCount = lightService.batchUpdateContact(request);
            if (updatedCount == 0) {
                AlertDialog.showWarning("批次修改", "找不到可修改的信眾資料");
                return false;
            }

            Set<Integer> updatedIds = new HashSet<>(request.memberIds());
            for (LightMember member : allMember) {
                if (!updatedIds.contains(member.getId())) {
                    continue;
                }
                if (request.updatePhone()) {
                    member.setPhone(request.phone());
                }
                if (request.updateAddress()) {
                    member.setZipCode(request.zipCode());
                    member.setAddress(request.address());
                }
            }

            memberTable.refresh();
            LightMember selectedMember = memberTable.getSelectionModel().getSelectedItem();
            if (selectedMember != null && updatedIds.contains(selectedMember.getId())) {
                setMemberData(selectedMember);
            }
            if (referenceMember != null && updatedIds.contains(referenceMember.getId())) {
                if (request.updatePhone()) {
                    referenceMember.setPhone(request.phone());
                }
                if (request.updateAddress()) {
                    referenceMember.setZipCode(request.zipCode());
                    referenceMember.setAddress(request.address());
                }
            }

            AlertDialog.showInfo("批次修改", "已批次修改 " + updatedCount + " 筆信眾資料");
            return true;
        } catch (SQLException e) {
            AlertDialog.showError("批次修改", "批次修改失敗：" + e.getMessage());
            return false;
        }
    }

    private boolean hasSavedMemberData() {
        Integer memberId = Util.parseInteger(Util.trimLeadingZeros(idField.getText()));
        if (memberId == null || allMember.isEmpty()) {
            return false;
        }
        try {
            return lightService != null && lightService.exists(memberId);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private int getCurrentRocYear() {
        return LocalDate.now().getYear() - 1911;
    }

    private record DonationDateCriteria(boolean all, Integer year, LocalDate date) {
        static DonationDateCriteria allRecords() {
            return new DonationDateCriteria(true, null, null);
        }

        static DonationDateCriteria forYear(int year) {
            return new DonationDateCriteria(false, year, null);
        }

        static DonationDateCriteria exactDate(LocalDate date) {
            return new DonationDateCriteria(false, null, date);
        }

        boolean matches(String donationDate) {
            if (all) {
                return true;
            }
            LocalDate parsedDate = parse(donationDate);
            if (parsedDate == null) {
                return false;
            }
            return date != null ? date.equals(parsedDate) : Objects.equals(year, parsedDate.getYear());
        }

        private static LocalDate parse(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String[] parts = value.trim().replace('/', '.').replace('-', '.').split("\\.");
            if (parts.length != 3) {
                return null;
            }
            try {
                int parsedYear = Integer.parseInt(parts[0]);
                int month = Integer.parseInt(parts[1]);
                int day = Integer.parseInt(parts[2]);
                return LocalDate.of(parsedYear < 1912 ? parsedYear + 1911 : parsedYear, month, day);
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private record DonationSupplementInput(DictionaryItem reason, String receiptNo) {
    }

    private enum DonationMode {
        BROWSE,
        ADD,
        EDIT
    }

    private void updateToggleButtonStyle() {
        if (isSplitMember) {
            btnToggle.getStyleClass().removeAll("btn-yellow"); // 安全起見用 removeAll
            if (!btnToggle.getStyleClass().contains("btn-pink")) {
                btnToggle.getStyleClass().add("btn-pink");
            }
        } else {
            btnToggle.getStyleClass().removeAll("btn-pink");
            if (!btnToggle.getStyleClass().contains("btn-yellow")) {
                btnToggle.getStyleClass().add("btn-yellow");
            }
        }
        btnToggle.setText(isSplitMember ? "←" : "→");
    }

    private void clearForm(Pane container) {
        for (Node node : container.getChildren()) {
            // 處理 HBox 或 VBox 嵌套的情況 (例如地址欄位包在 HBox 裡)
            if (node instanceof Pane) {
                clearForm((Pane) node);
            }
            // 清除 TextField
            else if (node instanceof TextField) {
                ((TextField) node).clear();
            }
            // 清除 ComboBox
            else if (node instanceof ComboBox) {
                ((ComboBox<?>) node).getSelectionModel().clearSelection();
            }
            // 清除 CheckBox
            else if (node instanceof CheckBox) {
                ((CheckBox) node).setSelected(false);
            }
            // 清除 DatePicker
            else if (node instanceof DatePicker) {
                ((DatePicker) node).setValue(null);
            }
        }
    }

    private boolean validateForm() {
        clearAllErrors();
        boolean valid = true;

        if (Util.isEmpty(idField.getText())) {
            setError(idField, "請輸入電腦編號");
            valid = false;
        }

        if (Util.isEmpty(nameField.getText())) {
            setError(nameField, "請輸入姓名");
            valid = false;
        }

        if (genderBox.getValue() == null) {
            setError(genderBox, "請選擇性別");
            valid = false;
        }

        if (Util.isEmpty(zipCodeField.getText())) {
            setError(zipCodeField, "請輸入郵遞區號");
            valid = false;
        }

        if (Util.isEmpty(addressField.getText())) {
            setError(addressField, "請輸入地址");
            valid = false;
        }

        if (Util.isEmpty(birthSunField.getText() )) {
            setError(birthSunField, "請輸入國曆生日");
            valid = false;
        }

        if (Util.isEmpty(birthMoonField.getText())) {
            setError(birthMoonField, "請輸入農曆生日");
            valid = false;
        }

        return valid;
    }

    private boolean validateDonationForm() {
        clearDonationErrors();
        boolean valid = true;
        if (donateTypeField.getSelectionModel().isEmpty()) {
            setError(donateTypeField, "請選擇款項類別");
            valid = false;
        }

        if (donationMode == DonationMode.EDIT && Util.isEmpty(receiptNoField.getText())) {
            setError(receiptNoField, "請輸入收據編號");
            valid = false;
        }

        if (donateDateField.getValue() == null) {
            setError(donateDateField, "請輸入捐款日期");
            valid = false;
        }

        if (Util.isEmpty(amountField.getText())) {
            setError(amountField, "請輸入金額");
            valid = false;
        }
        return valid;
    }

    private void setError(Control field, String message) {
        if (field instanceof DatePicker) {
            field.setStyle("-fx-border-color: red;");
        } else {
            field.getStyleClass().add("error");
        }

        showTooltip(field, message);
    }

    private void clearError(Control field) {
        if (field instanceof DatePicker) {
            field.setStyle(null);
        } else {
            field.getStyleClass().remove("error");
        }
        field.setTooltip(null);
    }

    private void showTooltip(Control field, String message) {
        Tooltip tooltip = new Tooltip(message);
        field.setTooltip(tooltip);
    }

    private void clearAllErrors() {
        clearError(idField);
        clearError(nameField);
        clearError(genderBox);
        clearError(zipCodeField);
        clearError(addressField);
        clearError(birthSunField);
        clearError(birthMoonField);
    }

    private void clearDonationErrors() {
        clearError(donateTypeField);
        clearError(receiptNoField);
        clearError(donateDateField);
        clearError(amountField);
    }

    private String normalizeRocDate(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        try {
            String trimmed = text.trim();
            boolean leap = trimmed.endsWith("+");
            String body = leap ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
            String[] parts = body.split("[.\\-/]");
            if (parts.length < 3) {
                return text;
            }

            int y = Integer.parseInt(parts[0].trim());
            if (y > 1911) {
                y -= 1911;
            }
            int m = Integer.parseInt(parts[1].trim());
            int d = Integer.parseInt(parts[2].trim());

            return String.format("%03d.%02d.%02d%s", y, m, d, leap ? "+" : "");
        } catch (Exception e) {
            return text;
        }
    }

    private boolean isValidRocDateFormat(String text) {
        return text != null && text.matches("\\d{2,3}\\.\\d{1,2}\\.\\d{1,2}");
    }

    private LocalDate parseRocDate(String text) {

        try {
            if (text == null || text.trim().isEmpty()) return null;

            String[] parts = text.split("\\.");

            int rocYear = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]);
            int day = Integer.parseInt(parts[2]);

            int year = rocYear + 1911;

            return LocalDate.of(year, month, day);

        } catch (Exception e) {
            return null;
        }
    }

    private Integer calculateTraditionAge(int year) {
        int currentYear = LocalDate.now().getYear();
        return currentYear - year + 1;
    }

    private final String[] ZODIAC = {
            "猴","雞","狗","豬","鼠","牛","虎","兔","龍","蛇","馬","羊"
    };

    private String getZodiac(int year) {
        return ZODIAC[year % 12];
    }

    private final String[] GAN = {
            "甲","乙","丙","丁","戊","己","庚","辛","壬","癸"
    };

    private final String[] ZHI = {
            "子","丑","寅","卯","辰","巳","午","未","申","酉","戌","亥"
    };

    private String getYearCycle(int year) {
        return GAN[(year - 4) % 10] + ZHI[(year - 4) % 12];
    }

}
