package fh.server.hospital;

import fh.common.BusinessException;
import jxl.*;
import java.io.ByteArrayInputStream;
import java.time.ZoneOffset;
import java.util.*;

/** 只处理 XLS 格式和坐标。业务规则与管理窗口共用 HospitalService。 */
final class HospitalWorkbook {
    private static final String[] DOCTORS = {"医生ID", "姓名", "密码", "科室", "职称", "专长"};
    private static final String[] SLOTS = {"医生ID", "排班日期", "开始时间", "结束时间", "总号源"};
    private static final String[] DOCTOR_KEYS = {"id", "name", "pwd", "department", "title", "specialty"};
    private static final String[] SLOT_KEYS = {"doctorId", "schedDate", "startTime", "endTime", "capacity"};

    static final class Row {
        final String sheet, number;
        final Map<String, String> fields = new LinkedHashMap<>();
        Row(String sheet, int number) {
            this.sheet = sheet;
            this.number = String.valueOf(number);
        }
        boolean isDoctor() { return sheet.equals("医生信息"); }
    }

    static List<Row> read(String content) throws BusinessException {
        if (content == null || content.isEmpty()) throw new BusinessException(400, "请先选择 XLS 文件");
        Workbook book = null;
        try {
            byte[] bytes = Base64.getDecoder().decode(content);
            if (bytes.length > 2 * 1024 * 1024) throw new BusinessException(400, "文件不能超过 2 MiB");
            WorkbookSettings settings = new WorkbookSettings();
            settings.setSuppressWarnings(true);
            book = Workbook.getWorkbook(new ByteArrayInputStream(bytes), settings);
            for (String name : book.getSheetNames()) {
                if (!name.equals("医生信息") && !name.equals("医生排班")) {
                    throw new BusinessException(400, "工作表“" + name + "”无法识别，请使用“医生信息”或“医生排班”");
                }
            }
            List<Row> rows = new ArrayList<>();
            readSheet(book.getSheet("医生信息"), DOCTORS, DOCTOR_KEYS, rows);
            readSheet(book.getSheet("医生排班"), SLOTS, SLOT_KEYS, rows);
            if (rows.isEmpty()) throw new BusinessException(400, "工作表中没有可导入的数据");
            return rows;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "无法读取文件，请使用未加密的 Excel 97–2003 工作簿（.xls）");
        } finally {
            if (book != null) book.close();
        }
    }

    private static void readSheet(Sheet sheet, String[] headers, String[] keys, List<Row> rows) throws BusinessException {
        if (sheet == null) return;
        if (sheet.getRows() == 0 || sheet.getColumns() != headers.length) {
            throw new BusinessException(400, sheet.getName() + " 第1行应有 " + headers.length + " 列，请按模板填写");
        }
        for (int i = 0; i < headers.length; i++) {
            if (!headers[i].equals(sheet.getCell(i, 0).getContents().trim())) {
                throw new BusinessException(400, sheet.getName() + " 第1行第" + (i + 1) + "列应为“" + headers[i] + "”");
            }
        }
        for (int r = 1; r < sheet.getRows(); r++) {
            Row row = new Row(sheet.getName(), r + 1);
            for (int i = 0; i < keys.length; i++) {
                Cell cell = sheet.getCell(i, r);
                String value = cell.getContents();
                if (cell instanceof DateCell && !row.isDoctor() && i >= 1 && i <= 3) {
                    // JXL 用 UTC 表示 Excel 无时区的日期和时间。
                    java.time.LocalDateTime time = ((DateCell) cell).getDate().toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime();
                    value = i == 1 ? time.toLocalDate().toString() : time.toLocalTime().toString();
                }
                row.fields.put(keys[i], keys[i].equals("pwd") ? value : value.trim());
            }
            if (!row.fields.values().stream().allMatch(String::isEmpty)) rows.add(row);
            if (rows.size() > 500) throw new BusinessException(400, "每次最多导入 500 行，请分批处理");
        }
    }
}
