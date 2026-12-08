package tw.org.il.dongsheng.templeapp.util;

import javafx.geometry.Pos;
import javafx.print.PageOrientation;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import tw.org.il.dongsheng.templeapp.model.Donation;
import tw.org.il.dongsheng.templeapp.model.LightMember;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 套版列印捐款收據（A4 直式，上半部第一聯存根聯、下半部第二聯收執聯）。
 */
public final class DonationReceiptReportBuilder {
    private static final double PAGE_WIDTH = 794;
    private static final double PAGE_HEIGHT = 1123;
    private static final double HALF_HEIGHT = PAGE_HEIGHT / 2.0;
    private static final NumberFormat INTEGER_FORMAT = NumberFormat.getIntegerInstance(Locale.TAIWAN);
    private static final String FONT_FAMILY = "System";

    private static final Map<Character, String> CODE39_PATTERNS = Map.ofEntries(
            Map.entry('0', "nnnwwnwnn"),
            Map.entry('1', "wnnwnnnnw"),
            Map.entry('2', "nnwwnnnnw"),
            Map.entry('3', "wnwwnnnnn"),
            Map.entry('4', "nnnwwnnnw"),
            Map.entry('5', "wnnwwnnnn"),
            Map.entry('6', "nnwwwnnnn"),
            Map.entry('7', "nnnwnnwnw"),
            Map.entry('8', "wnnwnnwnn"),
            Map.entry('9', "nnwwnnwnn"),
            Map.entry('-', "nwnnnnwnw"),
            Map.entry('*', "nwnnwnwnn")
    );

    private DonationReceiptReportBuilder() {
    }

    private record HalfOffsets(
            double dateY,
            double donorY,
            double addressY,
            double phoneY,
            double chineseAmountY,
            double numericAmountY,
            double directorY,
            double operatorY,
            double barcodeY,
            double barcodeTextY
    ) {
    }

    private static final HalfOffsets FIRST_HALF_OFFSETS = new HalfOffsets(
            134, 172, 217, 263, 308, 353, 482, 486, 480, 501
    );

    private static final HalfOffsets SECOND_HALF_OFFSETS = new HalfOffsets(
            130, 176, 222, 267, 312, 358, 478, 482, 476, 497
    );

    public static List<Region> buildReceiptPages(
            LightMember member,
            Donation donation,
            String receiptDateText,
            String receiptNo,
            boolean isSupplement,
            String directorName,
            String operatorName
    ) {
        Pane page = new Pane();
        page.setPrefSize(PAGE_WIDTH, PAGE_HEIGHT);
        page.setMinSize(PAGE_WIDTH, PAGE_HEIGHT);
        page.setMaxSize(PAGE_WIDTH, PAGE_HEIGHT);
        page.setStyle("-fx-background-color: white;");
        PrintPreview.setPageOrientation(page, PageOrientation.PORTRAIT);
        PrintPreview.setZeroMargins(page, true);

        renderReceiptHalf(page, 0, FIRST_HALF_OFFSETS, member, donation, receiptDateText, receiptNo, isSupplement,
                directorName, operatorName, "第一聯：存根聯");
        renderReceiptHalf(page, HALF_HEIGHT, SECOND_HALF_OFFSETS, member, donation, receiptDateText, receiptNo, isSupplement,
                directorName, operatorName, "第二聯：收執聯");

        return List.of(page);
    }

    private static void renderReceiptHalf(
            Pane page,
            double yOffset,
            HalfOffsets offsets,
            LightMember member,
            Donation donation,
            String receiptDateText,
            String receiptNo,
            boolean isSupplement,
            String directorName,
            String operatorName,
            String copyLabel
    ) {
        LocalDate parsedDate = parseDate(receiptDateText);
        if (parsedDate == null) {
            parsedDate = LocalDate.now();
        }
        String formattedReceipt = formatReceiptNo(receiptNo, isSupplement);
        String donorName = member == null ? "" : safe(member.getDisplayName());
        String summary = donation == null ? "" : safe(donation.getSummary());
        String address = member == null ? "" : buildAddress(member);
        String phone = member == null ? "" : safe(member.getPhone());
        int amountValue = donation == null || donation.getAmount() == null ? 0 : donation.getAmount();
        String chineseAmount = formatChineseCurrency(amountValue);
        String numericAmount = INTEGER_FORMAT.format(amountValue);
        String memberCode = member != null && member.getId() != null
                ? String.format("%07d", member.getId())
                : "";

        // 日期、收據編號（位於表格上方；補據右方加「補」）
        addRocDateRow(page, parsedDate, 32, yOffset + offsets.dateY());
        addText(page, formattedReceipt, 416, yOffset + offsets.dateY(), 180, 26, 16, true);

        // 捐款名字、摘要（摘要顯示在大德那一行的格子右側並留間距）
        addText(page, donorName, 115, yOffset + offsets.donorY(), 410, 28, 17, false);
        addText(page, summary, 552, yOffset + offsets.donorY(), 210, 28, 15, false);

        // 地址（字體稍小避免過長印不下）
        addText(page, address, 115, yOffset + offsets.addressY(), 415, 28, 14, false);

        // 電話
        addText(page, phone, 115, yOffset + offsets.phoneY(), 300, 28, 17, false);

        // 中文金額、阿拉伯數字金額
        addText(page, chineseAmount, 115, yOffset + offsets.chineseAmountY(), 410, 28, 17, false);
        addText(page, numericAmount, 115, yOffset + offsets.numericAmountY(), 240, 28, 17, false);

        // 最下方（表格下方）：主任委員、經辦人、聯別、電腦編號條碼
        addDirectorRow(page, safe(directorName), 32, yOffset + offsets.directorY());
        addText(page, "經辦人：" + safe(operatorName), 272, yOffset + offsets.operatorY(), 145, 24, 14, false);
        addText(page, copyLabel, 423, yOffset + offsets.operatorY(), 140, 24, 14, false);

        if (!memberCode.isBlank()) {
            Pane barcodePane = buildCode39Barcode(memberCode, 156, 20);
            barcodePane.setLayoutX(575);
            barcodePane.setLayoutY(yOffset + offsets.barcodeY());
            page.getChildren().add(barcodePane);

            Label codeLabel = new Label(memberCode);
            codeLabel.setFont(Font.font(FONT_FAMILY, FontWeight.NORMAL, 13));
            codeLabel.setAlignment(Pos.CENTER);
            codeLabel.setPrefSize(156, 16);
            codeLabel.setLayoutX(575);
            codeLabel.setLayoutY(yOffset + offsets.barcodeTextY());
            page.getChildren().add(codeLabel);
        }
    }

    private static Pane buildCode39Barcode(String code, double targetWidth, double barHeight) {
        String encoded = "*" + code + "*";
        int totalUnits = 0;
        for (int i = 0; i < encoded.length(); i++) {
            String pattern = CODE39_PATTERNS.get(encoded.charAt(i));
            if (pattern == null) {
                continue;
            }
            for (int j = 0; j < pattern.length(); j++) {
                totalUnits += pattern.charAt(j) == 'w' ? 3 : 1;
            }
            if (i < encoded.length() - 1) {
                totalUnits += 1; // inter-character narrow gap
            }
        }

        Pane pane = new Pane();
        pane.setPrefSize(targetWidth, barHeight);
        if (totalUnits <= 0) {
            return pane;
        }

        double unitWidth = targetWidth / totalUnits;
        double x = 0;
        for (int i = 0; i < encoded.length(); i++) {
            String pattern = CODE39_PATTERNS.get(encoded.charAt(i));
            if (pattern == null) {
                continue;
            }
            for (int j = 0; j < pattern.length(); j++) {
                double w = (pattern.charAt(j) == 'w' ? 3 : 1) * unitWidth;
                if (j % 2 == 0) {
                    Rectangle bar = new Rectangle(x, 0, w, barHeight);
                    bar.setFill(Color.BLACK);
                    pane.getChildren().add(bar);
                }
                x += w;
            }
            x += unitWidth;
        }
        return pane;
    }

    private static void addRocDateRow(Pane page, LocalDate date, double x, double y) {
        int rocYear = date.getYear() - 1911;
        HBox box = new HBox(2);
        box.setLayoutX(x);
        box.setLayoutY(y);
        box.setAlignment(Pos.BASELINE_LEFT);
        box.getChildren().addAll(
                styledLabel("中華民國", 15, false),
                styledLabel(String.valueOf(rocYear), 18, true),
                styledLabel("年", 15, false),
                styledLabel(String.valueOf(date.getMonthValue()), 18, true),
                styledLabel("月", 15, false),
                styledLabel(String.valueOf(date.getDayOfMonth()), 18, true),
                styledLabel("日", 15, false)
        );
        page.getChildren().add(box);
    }

    private static void addDirectorRow(Pane page, String directorName, double x, double y) {
        HBox box = new HBox(4);
        box.setLayoutX(x);
        box.setLayoutY(y);
        box.setAlignment(Pos.BASELINE_LEFT);
        box.getChildren().addAll(
                styledLabel("主任委員：", 14, false),
                styledLabel(safe(directorName), 19, true)
        );
        page.getChildren().add(box);
    }

    private static Label styledLabel(String text, double fontSize, boolean bold) {
        Label label = new Label(safe(text));
        label.setFont(Font.font(FONT_FAMILY, bold ? FontWeight.BOLD : FontWeight.NORMAL, fontSize));
        label.setTextFill(Color.BLACK);
        return label;
    }

    private static void addText(
            Pane page,
            String text,
            double x,
            double y,
            double width,
            double height,
            double fontSize,
            boolean bold
    ) {
        Label label = new Label(safe(text));
        label.setLayoutX(x);
        label.setLayoutY(y);
        label.setPrefSize(width, height);
        label.setAlignment(Pos.CENTER_LEFT);
        label.setFont(Font.font(FONT_FAMILY, bold ? FontWeight.BOLD : FontWeight.NORMAL, fontSize));
        label.setTextFill(Color.BLACK);
        page.getChildren().add(label);
    }

    static String formatRocDate(String rawDate) {
        LocalDate date = parseDate(rawDate);
        if (date == null) {
            date = LocalDate.now();
        }
        int rocYear = date.getYear() - 1911;
        return String.format("中華民國 %d 年 %d 月 %d 日", rocYear, date.getMonthValue(), date.getDayOfMonth());
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            String[] parts = raw.trim().split("[.\\-/]");
            if (parts.length < 3) {
                return null;
            }
            int y = Integer.parseInt(parts[0].trim());
            int m = Integer.parseInt(parts[1].trim());
            int d = Integer.parseInt(parts[2].trim());
            if (y < 1912) {
                y += 1911;
            }
            return LocalDate.of(y, m, d);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String formatReceiptNo(String receiptNo, boolean isSupplement) {
        String base = safe(receiptNo).trim();
        if (!base.isEmpty() && base.chars().allMatch(Character::isDigit) && base.length() < 6) {
            base = String.format("%06d", Integer.parseInt(base));
        }
        if (isSupplement && !base.isEmpty()) {
            return base + "  補";
        }
        return base;
    }

    static String formatChineseCurrency(long amount) {
        if (amount <= 0) {
            return "新台幣零元整";
        }
        String[] largeUnits = {"", "萬", "億", "兆"};
        int[] groups = new int[4];
        long remaining = amount;
        int count = 0;
        while (remaining > 0 && count < groups.length) {
            groups[count++] = (int) (remaining % 10000);
            remaining /= 10000;
        }

        StringBuilder result = new StringBuilder("新台幣");
        boolean pendingZero = false;
        for (int index = count - 1; index >= 0; index--) {
            int group = groups[index];
            if (group == 0) {
                if (!result.toString().equals("新台幣")) {
                    pendingZero = true;
                }
                continue;
            }
            if (result.length() > 3 && (pendingZero || group < 1000)) {
                result.append('零');
            }
            result.append(financialGroup(group)).append(largeUnits[index]);
            pendingZero = false;
        }
        return result.append("元整").toString();
    }

    private static String financialGroup(int value) {
        String[] digits = {"零", "壹", "貳", "參", "肆", "伍", "陸", "柒", "捌", "玖"};
        String[] units = {"仟", "佰", "拾", ""};
        int divisor = 1000;
        StringBuilder result = new StringBuilder();
        boolean pendingZero = false;
        for (String unit : units) {
            int digit = value / divisor;
            value %= divisor;
            divisor /= 10;
            if (digit == 0) {
                pendingZero = !result.isEmpty() && value > 0;
                continue;
            }
            if (pendingZero) {
                result.append('零');
                pendingZero = false;
            }
            result.append(digits[digit]).append(unit);
        }
        return result.toString();
    }

    private static String buildAddress(LightMember member) {
        String address = safe(member.getAddress()).trim();
        if (!address.isEmpty()) {
            return address;
        }
        return (safe(member.getCity()) + safe(member.getDist())).trim();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
