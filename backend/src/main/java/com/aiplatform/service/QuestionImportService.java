package com.aiplatform.service;

import com.aiplatform.security.CurrentUser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class QuestionImportService {
    private static final List<String> SET_HEADERS = List.of(
            "question_set_code", "course_code", "chapter_code", "title", "mode",
            "draw_count", "pass_score", "sort_order"
    );
    private static final List<String> QUESTION_HEADERS = List.of(
            "question_code", "question_set_code", "course_code", "chapter_code", "question_type",
            "stem", "option_a", "option_b", "option_c", "option_d", "correct_answer",
            "explanation", "difficulty", "experience", "knowledge_points", "sort_order"
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Path assetRoot;
    private final int maxArchiveEntries;
    private final long maxUncompressedBytes;

    public QuestionImportService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            @Value("${app.storage.question-asset-dir}") String assetDir,
            @Value("${app.content-import.max-archive-entries:2000}") int maxArchiveEntries,
            @Value("${app.content-import.max-uncompressed-bytes:1073741824}") long maxUncompressedBytes
    ) throws IOException {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.assetRoot = Path.of(assetDir).toAbsolutePath().normalize();
        this.maxArchiveEntries = maxArchiveEntries;
        this.maxUncompressedBytes = maxUncompressedBytes;
        Files.createDirectories(this.assetRoot);
    }

    public byte[] template() throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            CellStyle headerStyle = headerStyle(workbook);
            Sheet sets = workbook.createSheet("题组");
            writeHeader(sets, SET_HEADERS, headerStyle);
            writeRow(sets, 1, List.of(
                    "ML-LR-BASIC", "ML-LR", "ML-LR-01", "线性回归基础练习", "ORDERED", "0", "60", "1"
            ));
            setColumnWidths(sets, SET_HEADERS.size());

            Sheet questions = workbook.createSheet("题目");
            writeHeader(questions, QUESTION_HEADERS, headerStyle);
            writeRow(questions, 1, List.of(
                    "ML-LR-001", "ML-LR-BASIC", "ML-LR", "ML-LR-01", "SINGLE",
                    "线性回归的主要目的是什么？", "分类数据", "聚类数据", "预测数值", "降维", "C",
                    "线性回归用于拟合连续数值目标。", "1", "10", "线性回归|监督学习", "1"
            ));
            writeRow(questions, 2, List.of(
                    "ML-LR-002", "ML-LR-BASIC", "ML-LR", "ML-LR-01", "MULTIPLE",
                    "以下哪些属于回归评价指标？", "MSE", "RMSE", "R²", "准确率", "A|B|C",
                    "MSE、RMSE 与 R² 常用于回归评价。", "2", "10", "模型评价", "2"
            ));
            writeRow(questions, 3, List.of(
                    "ML-LR-003", "ML-LR-BASIC", "ML-LR", "ML-LR-01", "TRUE_FALSE",
                    "梯度下降可以用于最小化损失函数。", "", "", "", "", "TRUE",
                    "梯度下降沿负梯度方向迭代更新参数。", "1", "10", "梯度下降", "3"
            ));
            writeRow(questions, 4, List.of(
                    "ML-LR-004", "ML-LR-BASIC", "ML-LR", "ML-LR-01", "FILL_BLANK",
                    "用于衡量预测值与真实值差异的函数称为____。", "", "", "", "", "损失函数|loss function",
                    "同义答案使用 | 分隔；多空答案使用 ;; 分隔。", "1", "10", "损失函数", "4"
            ));
            setColumnWidths(questions, QUESTION_HEADERS.size());

            Sheet guide = workbook.createSheet("说明");
            List<List<String>> guideRows = List.of(
                    List.of("项目", "填写规则"),
                    List.of("question_type", "SINGLE 单选、MULTIPLE 多选、TRUE_FALSE 判断、FILL_BLANK 填空"),
                    List.of("correct_answer", "单选 A；多选 A|C；判断 TRUE/FALSE；填空同义答案用 |，多空用 ;;"),
                    List.of("mode", "ORDERED 固定顺序；RANDOM 从题组中随机抽取 draw_count 道"),
                    List.of("资源图片", "将工作簿命名为 questions.xlsx，并与 assets/ 一起压缩为 ZIP；正文中写 assets/文件名"),
                    List.of("发布规则", "导入后统一为 DRAFT，管理员复核并发布题组后才对学生可见"),
                    List.of("编码规则", "编码必须唯一，只能包含字母、数字、点、下划线和短横线")
            );
            for (int i = 0; i < guideRows.size(); i++) {
                writeRow(guide, i, guideRows.get(i));
            }
            guide.getRow(0).getCell(0).setCellStyle(headerStyle);
            guide.getRow(0).getCell(1).setCellStyle(headerStyle);
            guide.setColumnWidth(0, 24 * 256);
            guide.setColumnWidth(1, 92 * 256);

            workbook.write(output);
            return output.toByteArray();
        }
    }

    public Map<String, Object> preview(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择 XLSX 或 ZIP 文件");
        }
        String originalName = file.getOriginalFilename() == null ? "questions.xlsx" : file.getOriginalFilename();
        String lower = originalName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".zip")) {
            throw new IllegalArgumentException("题库批量导入仅支持 .xlsx 或 .zip");
        }

        String batchId = UUID.randomUUID().toString().replace("-", "");
        Path batchAssets = assetRoot.resolve(batchId).normalize();
        byte[] workbookBytes;
        if (lower.endsWith(".zip")) {
            workbookBytes = readQuestionBundle(file.getInputStream(), batchAssets);
        } else {
            workbookBytes = file.getBytes();
        }

        ImportPayload payload;
        List<ImportIssue> errors = new ArrayList<>();
        List<ImportIssue> warnings = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(workbookBytes))) {
            payload = parseWorkbook(workbook, errors, warnings);
        } catch (Exception ex) {
            errors.add(new ImportIssue("工作簿", 0, "file", "无法解析 XLSX：" + ex.getMessage()));
            payload = new ImportPayload(List.of(), List.of());
        }
        validatePayload(payload, errors, warnings);

        ImportReport report = new ImportReport(
                errors.isEmpty(), payload.sets().size(), payload.questions().size(), errors, warnings
        );
        String assetBase = Files.exists(batchAssets) ? "/question-assets/" + batchId + "/" : null;
        jdbc.update("""
                        INSERT INTO question_import_batch(
                            id, original_name, payload_json, report_json, asset_base_path, status,
                            created_by, created_at, expires_at
                        ) VALUES(?, ?, ?, ?, ?, 'PREVIEWED', ?, CURRENT_TIMESTAMP, ?)
                        """,
                batchId,
                originalName,
                writeJson(payload),
                writeJson(report),
                assetBase,
                CurrentUser.id().orElse(null),
                LocalDateTime.now().plusHours(24)
        );
        return previewResult(batchId, originalName, assetBase, report);
    }

    public Map<String, Object> batch(String batchId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM question_import_batch WHERE id = ?", batchId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("导入批次不存在");
        }
        Map<String, Object> row = rows.get(0);
        String reportJson = stringValue(row, "REPORT_JSON", "report_json");
        try {
            ImportReport report = objectMapper.readValue(reportJson, ImportReport.class);
            return previewResult(
                    batchId,
                    stringValue(row, "ORIGINAL_NAME", "original_name"),
                    stringValue(row, "ASSET_BASE_PATH", "asset_base_path"),
                    report
            );
        } catch (Exception ex) {
            throw new IllegalStateException("导入批次报告损坏");
        }
    }

    @Transactional
    public Map<String, Object> commit(String batchId, boolean overwrite) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM question_import_batch WHERE id = ?", batchId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("导入批次不存在");
        }
        Map<String, Object> row = rows.get(0);
        String status = stringValue(row, "STATUS", "status");
        if ("COMMITTED".equals(status)) {
            throw new IllegalStateException("该批次已经提交过");
        }
        LocalDateTime expiresAt = dateTimeValue(row, "EXPIRES_AT", "expires_at");
        if (expiresAt != null && LocalDateTime.now().isAfter(expiresAt)) {
            throw new IllegalStateException("导入预览已过期，请重新上传");
        }

        try {
            ImportReport report = objectMapper.readValue(
                    stringValue(row, "REPORT_JSON", "report_json"), ImportReport.class);
            if (!report.valid()) {
                throw new IllegalStateException("导入文件仍有校验错误，不能提交");
            }
            boolean hasExisting = report.warnings().stream().anyMatch(issue -> "duplicate".equals(issue.field()));
            if (hasExisting && !overwrite) {
                throw new IllegalStateException("文件包含已存在编码；勾选明确覆盖后才能提交");
            }
            ImportPayload payload = objectMapper.readValue(
                    stringValue(row, "PAYLOAD_JSON", "payload_json"), ImportPayload.class);
            String assetBase = stringValue(row, "ASSET_BASE_PATH", "asset_base_path");
            Map<String, Long> questionIds = upsertQuestions(payload.questions(), overwrite, assetBase);
            int setCount = upsertSets(payload.sets(), payload.questions(), questionIds, overwrite);
            jdbc.update("""
                            UPDATE question_import_batch
                            SET status = 'COMMITTED', committed_at = CURRENT_TIMESTAMP
                            WHERE id = ?
                            """, batchId);
            return Map.of(
                    "batchId", batchId,
                    "status", "COMMITTED",
                    "questionCount", questionIds.size(),
                    "questionSetCount", setCount,
                    "published", false,
                    "message", "导入完成，内容处于草稿状态，请复核后发布"
            );
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("提交导入失败：" + ex.getMessage());
        }
    }

    private Map<String, Long> upsertQuestions(List<ImportQuestion> questions, boolean overwrite, String assetBase) {
        Map<String, Long> ids = new LinkedHashMap<>();
        for (ImportQuestion item : questions) {
            List<Long> existing = jdbc.queryForList(
                    "SELECT id FROM question_bank WHERE question_code = ?", Long.class, item.questionCode());
            String stem = rewriteAssets(item.stem(), assetBase);
            String explanation = rewriteAssets(item.explanation(), assetBase);
            String optionsJson = optionsJson(item);
            Long courseId = courseId(item.courseCode());
            Long chapterId = chapterId(item.chapterCode());
            if (existing.isEmpty()) {
                jdbc.update("""
                                INSERT INTO question_bank(
                                    question_code, course_id, chapter_id, question_type, stem, options_json,
                                    correct_answer, explanation, difficulty, experience, knowledge_points,
                                    status, created_by, created_at, updated_at
                                ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                                """,
                        item.questionCode(), courseId, chapterId, item.questionType(), stem, optionsJson,
                        item.correctAnswer(), explanation, item.difficulty(), item.experience(),
                        item.knowledgePoints(), CurrentUser.id().orElse(null)
                );
                ids.put(item.questionCode(), jdbc.queryForObject("SELECT MAX(id) FROM question_bank", Long.class));
            } else {
                if (!overwrite) {
                    throw new IllegalStateException("题目编码已存在：" + item.questionCode());
                }
                Long id = existing.get(0);
                jdbc.update("""
                                UPDATE question_bank
                                SET course_id = ?, chapter_id = ?, question_type = ?, stem = ?, options_json = ?,
                                    correct_answer = ?, explanation = ?, difficulty = ?, experience = ?,
                                    knowledge_points = ?, status = 'DRAFT', updated_at = CURRENT_TIMESTAMP
                                WHERE id = ?
                                """,
                        courseId, chapterId, item.questionType(), stem, optionsJson, item.correctAnswer(),
                        explanation, item.difficulty(), item.experience(), item.knowledgePoints(), id
                );
                ids.put(item.questionCode(), id);
            }
        }
        return ids;
    }

    private int upsertSets(
            List<ImportSet> sets,
            List<ImportQuestion> questions,
            Map<String, Long> questionIds,
            boolean overwrite
    ) {
        Map<String, List<ImportQuestion>> grouped = new LinkedHashMap<>();
        for (ImportQuestion question : questions) {
            for (String code : question.questionSetCode().split("\\|")) {
                if (!code.isBlank()) {
                    grouped.computeIfAbsent(code.trim(), ignored -> new ArrayList<>()).add(question);
                }
            }
        }
        for (ImportSet item : sets) {
            Long courseId = courseId(item.courseCode());
            Long chapterId = chapterId(item.chapterCode());
            List<Long> existing = jdbc.queryForList(
                    "SELECT id FROM question_set WHERE set_code = ?", Long.class, item.questionSetCode());
            Long setId;
            Long resourceId;
            if (existing.isEmpty()) {
                jdbc.update("""
                                INSERT INTO learning_resource(
                                    chapter_id, type, title, difficulty, experience, completed, rewarded,
                                    sort_order, created_at, updated_at
                                ) VALUES(?, 'QUESTION', ?, 1, 0, FALSE, FALSE, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                                """, chapterId, item.title(), item.sortOrder());
                resourceId = jdbc.queryForObject("SELECT MAX(id) FROM learning_resource", Long.class);
                jdbc.update("""
                                INSERT INTO question_set(
                                    set_code, resource_id, course_id, chapter_id, title, mode, draw_count,
                                    pass_score, status, sort_order, created_by, created_at, updated_at
                                ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                                """,
                        item.questionSetCode(), resourceId, courseId, chapterId, item.title(), item.mode(),
                        item.drawCount(), item.passScore(), item.sortOrder(), CurrentUser.id().orElse(null)
                );
                setId = jdbc.queryForObject("SELECT MAX(id) FROM question_set", Long.class);
            } else {
                if (!overwrite) {
                    throw new IllegalStateException("题组编码已存在：" + item.questionSetCode());
                }
                setId = existing.get(0);
                resourceId = jdbc.queryForObject("SELECT resource_id FROM question_set WHERE id = ?", Long.class, setId);
                jdbc.update("""
                                UPDATE question_set
                                SET course_id = ?, chapter_id = ?, title = ?, mode = ?, draw_count = ?,
                                    pass_score = ?, status = 'DRAFT', sort_order = ?, updated_at = CURRENT_TIMESTAMP
                                WHERE id = ?
                                """,
                        courseId, chapterId, item.title(), item.mode(), item.drawCount(), item.passScore(),
                        item.sortOrder(), setId
                );
                jdbc.update("""
                                UPDATE learning_resource
                                SET chapter_id = ?, title = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                                WHERE id = ?
                                """, chapterId, item.title(), item.sortOrder(), resourceId);
                jdbc.update("DELETE FROM question_set_question WHERE question_set_id = ?", setId);
            }
            List<ImportQuestion> setQuestions = grouped.getOrDefault(item.questionSetCode(), List.of()).stream()
                    .sorted((left, right) -> Integer.compare(left.sortOrder(), right.sortOrder()))
                    .toList();
            int order = 1;
            for (ImportQuestion question : setQuestions) {
                Long questionId = questionIds.get(question.questionCode());
                jdbc.update("""
                                INSERT INTO question_set_question(question_set_id, question_id, sort_order, created_at)
                                VALUES(?, ?, ?, CURRENT_TIMESTAMP)
                                """, setId, questionId, question.sortOrder() <= 0 ? order : question.sortOrder());
                order++;
            }
        }
        return sets.size();
    }

    private ImportPayload parseWorkbook(
            Workbook workbook,
            List<ImportIssue> errors,
            List<ImportIssue> warnings
    ) {
        Sheet setSheet = workbook.getSheet("题组");
        Sheet questionSheet = workbook.getSheet("题目");
        if (setSheet == null) {
            errors.add(new ImportIssue("题组", 0, "sheet", "缺少“题组”工作表"));
        }
        if (questionSheet == null) {
            errors.add(new ImportIssue("题目", 0, "sheet", "缺少“题目”工作表"));
        }
        List<ImportSet> sets = setSheet == null ? List.of() : parseSets(setSheet, errors);
        List<ImportQuestion> questions = questionSheet == null ? List.of() : parseQuestions(questionSheet, errors);
        return new ImportPayload(sets, questions);
    }

    private List<ImportSet> parseSets(Sheet sheet, List<ImportIssue> errors) {
        Map<String, Integer> headers = headerMap(sheet, SET_HEADERS, errors);
        List<ImportSet> rows = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        for (int index = 1; index <= sheet.getLastRowNum(); index++) {
            Row row = sheet.getRow(index);
            if (row == null || isBlank(row, formatter)) {
                continue;
            }
            try {
                rows.add(new ImportSet(
                        text(row, headers, "question_set_code", formatter),
                        text(row, headers, "course_code", formatter),
                        text(row, headers, "chapter_code", formatter),
                        text(row, headers, "title", formatter),
                        upper(text(row, headers, "mode", formatter), "ORDERED"),
                        integer(row, headers, "draw_count", formatter, 0),
                        integer(row, headers, "pass_score", formatter, 60),
                        integer(row, headers, "sort_order", formatter, index)
                ));
            } catch (Exception ex) {
                errors.add(new ImportIssue("题组", index + 1, "row", ex.getMessage()));
            }
        }
        return rows;
    }

    private List<ImportQuestion> parseQuestions(Sheet sheet, List<ImportIssue> errors) {
        Map<String, Integer> headers = headerMap(sheet, QUESTION_HEADERS, errors);
        List<ImportQuestion> rows = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        for (int index = 1; index <= sheet.getLastRowNum(); index++) {
            Row row = sheet.getRow(index);
            if (row == null || isBlank(row, formatter)) {
                continue;
            }
            try {
                rows.add(new ImportQuestion(
                        text(row, headers, "question_code", formatter),
                        text(row, headers, "question_set_code", formatter),
                        text(row, headers, "course_code", formatter),
                        text(row, headers, "chapter_code", formatter),
                        upper(text(row, headers, "question_type", formatter), "SINGLE"),
                        text(row, headers, "stem", formatter),
                        text(row, headers, "option_a", formatter),
                        text(row, headers, "option_b", formatter),
                        text(row, headers, "option_c", formatter),
                        text(row, headers, "option_d", formatter),
                        text(row, headers, "correct_answer", formatter),
                        text(row, headers, "explanation", formatter),
                        integer(row, headers, "difficulty", formatter, 1),
                        integer(row, headers, "experience", formatter, 0),
                        text(row, headers, "knowledge_points", formatter),
                        integer(row, headers, "sort_order", formatter, index)
                ));
            } catch (Exception ex) {
                errors.add(new ImportIssue("题目", index + 1, "row", ex.getMessage()));
            }
        }
        return rows;
    }

    private void validatePayload(ImportPayload payload, List<ImportIssue> errors, List<ImportIssue> warnings) {
        if (payload.sets().isEmpty()) {
            errors.add(new ImportIssue("题组", 0, "content", "至少需要一个题组"));
        }
        if (payload.questions().isEmpty()) {
            errors.add(new ImportIssue("题目", 0, "content", "至少需要一道题目"));
        }
        Set<String> setCodes = new LinkedHashSet<>();
        int row = 2;
        for (ImportSet set : payload.sets()) {
            validateCode(set.questionSetCode(), "题组", row, "question_set_code", errors);
            required(set.courseCode(), "题组", row, "course_code", errors);
            required(set.chapterCode(), "题组", row, "chapter_code", errors);
            required(set.title(), "题组", row, "title", errors);
            if (!Set.of("ORDERED", "RANDOM").contains(set.mode())) {
                errors.add(new ImportIssue("题组", row, "mode", "仅支持 ORDERED 或 RANDOM"));
            }
            if (set.passScore() < 0 || set.passScore() > 100) {
                errors.add(new ImportIssue("题组", row, "pass_score", "及格分必须在 0 到 100 之间"));
            }
            if (!setCodes.add(set.questionSetCode())) {
                errors.add(new ImportIssue("题组", row, "question_set_code", "文件内题组编码重复"));
            }
            checkCourseAndChapter(set.courseCode(), set.chapterCode(), "题组", row, errors);
            if (exists("question_set", "set_code", set.questionSetCode())) {
                warnings.add(new ImportIssue("题组", row, "duplicate", "题组编码已存在，提交时需要明确覆盖"));
            }
            row++;
        }

        Set<String> questionCodes = new HashSet<>();
        row = 2;
        for (ImportQuestion question : payload.questions()) {
            validateCode(question.questionCode(), "题目", row, "question_code", errors);
            required(question.questionSetCode(), "题目", row, "question_set_code", errors);
            required(question.stem(), "题目", row, "stem", errors);
            required(question.correctAnswer(), "题目", row, "correct_answer", errors);
            if (!Set.of("SINGLE", "MULTIPLE", "TRUE_FALSE", "FILL_BLANK").contains(question.questionType())) {
                errors.add(new ImportIssue("题目", row, "question_type", "不支持的题型"));
            }
            for (String code : question.questionSetCode().split("\\|")) {
                if (!setCodes.contains(code.trim())) {
                    errors.add(new ImportIssue("题目", row, "question_set_code", "引用了文件中不存在的题组：" + code));
                }
            }
            if (("SINGLE".equals(question.questionType()) || "MULTIPLE".equals(question.questionType()))
                    && (question.optionA().isBlank() || question.optionB().isBlank())) {
                errors.add(new ImportIssue("题目", row, "options", "单选题和多选题至少填写 option_a、option_b"));
            }
            validateAnswer(question, row, errors);
            if (question.difficulty() < 1 || question.difficulty() > 5) {
                errors.add(new ImportIssue("题目", row, "difficulty", "难度必须在 1 到 5 之间"));
            }
            if (!questionCodes.add(question.questionCode())) {
                errors.add(new ImportIssue("题目", row, "question_code", "文件内题目编码重复"));
            }
            checkCourseAndChapter(question.courseCode(), question.chapterCode(), "题目", row, errors);
            if (exists("question_bank", "question_code", question.questionCode())) {
                warnings.add(new ImportIssue("题目", row, "duplicate", "题目编码已存在，提交时需要明确覆盖"));
            }
            row++;
        }
    }

    private void validateAnswer(ImportQuestion question, int row, List<ImportIssue> errors) {
        String answer = question.correctAnswer().trim().toUpperCase(Locale.ROOT);
        if ("SINGLE".equals(question.questionType()) && !Set.of("A", "B", "C", "D").contains(answer)) {
            errors.add(new ImportIssue("题目", row, "correct_answer", "单选题答案应为 A、B、C 或 D"));
        }
        if ("MULTIPLE".equals(question.questionType())) {
            Set<String> values = new HashSet<>(java.util.Arrays.asList(answer.split("\\|")));
            if (values.size() < 2 || !Set.of("A", "B", "C", "D").containsAll(values)) {
                errors.add(new ImportIssue("题目", row, "correct_answer", "多选题答案格式示例：A|C"));
            }
        }
        if ("TRUE_FALSE".equals(question.questionType()) && !Set.of("TRUE", "FALSE").contains(answer)) {
            errors.add(new ImportIssue("题目", row, "correct_answer", "判断题答案只能为 TRUE 或 FALSE"));
        }
    }

    private byte[] readQuestionBundle(InputStream input, Path batchAssets) throws IOException {
        byte[] workbook = null;
        int entries = 0;
        long totalBytes = 0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > maxArchiveEntries) {
                    throw new IllegalArgumentException("ZIP 文件条目过多");
                }
                String name = entry.getName().replace('\\', '/');
                validateArchivePath(name);
                if (entry.isDirectory()) {
                    continue;
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = zip.read(buffer)) >= 0) {
                    totalBytes += read;
                    if (totalBytes > maxUncompressedBytes) {
                        throw new IllegalArgumentException("ZIP 解压后内容超过限制");
                    }
                    output.write(buffer, 0, read);
                }
                if ("questions.xlsx".equalsIgnoreCase(name)) {
                    workbook = output.toByteArray();
                } else if (name.toLowerCase(Locale.ROOT).startsWith("assets/")) {
                    Path target = batchAssets.resolve(name).normalize();
                    if (!target.startsWith(batchAssets)) {
                        throw new IllegalArgumentException("ZIP 中存在非法路径");
                    }
                    Files.createDirectories(target.getParent());
                    Files.copy(new ByteArrayInputStream(output.toByteArray()), target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        if (workbook == null) {
            throw new IllegalArgumentException("ZIP 根目录缺少 questions.xlsx");
        }
        return workbook;
    }

    private void validateArchivePath(String name) {
        if (name.isBlank() || name.startsWith("/") || name.contains("../") || name.contains(":") || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("ZIP 中存在非法路径：" + name);
        }
    }

    private Map<String, Integer> headerMap(Sheet sheet, List<String> required, List<ImportIssue> errors) {
        Row header = sheet.getRow(0);
        Map<String, Integer> result = new HashMap<>();
        DataFormatter formatter = new DataFormatter();
        if (header != null) {
            for (Cell cell : header) {
                result.put(formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT), cell.getColumnIndex());
            }
        }
        for (String name : required) {
            if (!result.containsKey(name)) {
                errors.add(new ImportIssue(sheet.getSheetName(), 1, name, "缺少列：" + name));
            }
        }
        return result;
    }

    private String text(Row row, Map<String, Integer> headers, String key, DataFormatter formatter) {
        Integer column = headers.get(key);
        if (column == null) {
            return "";
        }
        Cell cell = row.getCell(column);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private int integer(Row row, Map<String, Integer> headers, String key, DataFormatter formatter, int fallback) {
        String value = text(row, headers, key, formatter);
        if (value.isBlank()) {
            return fallback;
        }
        try {
            return (int) Math.round(Double.parseDouble(value));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(key + " 必须是整数");
        }
    }

    private boolean isBlank(Row row, DataFormatter formatter) {
        for (Cell cell : row) {
            if (!formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private CellStyle headerStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void writeHeader(Sheet sheet, List<String> headers, CellStyle style) {
        Row row = sheet.createRow(0);
        for (int index = 0; index < headers.size(); index++) {
            Cell cell = row.createCell(index);
            cell.setCellValue(headers.get(index));
            cell.setCellStyle(style);
        }
        sheet.createFreezePane(0, 1);
        sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, headers.size() - 1));
    }

    private void writeRow(Sheet sheet, int rowIndex, List<String> values) {
        Row row = sheet.createRow(rowIndex);
        for (int index = 0; index < values.size(); index++) {
            row.createCell(index).setCellValue(values.get(index));
        }
    }

    private void setColumnWidths(Sheet sheet, int count) {
        for (int index = 0; index < count; index++) {
            sheet.setColumnWidth(index, index == 5 ? 54 * 256 : 22 * 256);
        }
    }

    private void checkCourseAndChapter(
            String courseCode,
            String chapterCode,
            String sheet,
            int row,
            List<ImportIssue> errors
    ) {
        if (!courseCode.isBlank() && !exists("course", "course_code", courseCode)) {
            errors.add(new ImportIssue(sheet, row, "course_code", "课程编码不存在：" + courseCode));
        }
        if (!chapterCode.isBlank() && !exists("course_chapter", "chapter_code", chapterCode)) {
            errors.add(new ImportIssue(sheet, row, "chapter_code", "章节编码不存在：" + chapterCode));
        }
    }

    private void required(String value, String sheet, int row, String field, List<ImportIssue> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new ImportIssue(sheet, row, field, field + " 不能为空"));
        }
    }

    private void validateCode(String value, String sheet, int row, String field, List<ImportIssue> errors) {
        required(value, sheet, row, field, errors);
        if (value != null && !value.isBlank() && !value.matches("[A-Za-z0-9][A-Za-z0-9._-]{1,99}")) {
            errors.add(new ImportIssue(sheet, row, field, "编码只能包含字母、数字、点、下划线和短横线"));
        }
    }

    private boolean exists(String table, String column, String value) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Long.class, value);
        return count != null && count > 0;
    }

    private Long courseId(String code) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM course WHERE course_code = ?", Long.class, code);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("课程编码不存在：" + code);
        }
        return ids.get(0);
    }

    private Long chapterId(String code) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM course_chapter WHERE chapter_code = ?", Long.class, code);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("章节编码不存在：" + code);
        }
        return ids.get(0);
    }

    private String optionsJson(ImportQuestion item) {
        if (!Set.of("SINGLE", "MULTIPLE").contains(item.questionType())) {
            return null;
        }
        List<Map<String, String>> options = new ArrayList<>();
        addOption(options, "A", item.optionA());
        addOption(options, "B", item.optionB());
        addOption(options, "C", item.optionC());
        addOption(options, "D", item.optionD());
        return writeJson(options);
    }

    private void addOption(List<Map<String, String>> options, String key, String label) {
        if (label != null && !label.isBlank()) {
            options.add(Map.of("key", key, "label", label.trim()));
        }
    }

    private String rewriteAssets(String content, String assetBase) {
        if (content == null || content.isBlank() || assetBase == null || assetBase.isBlank()) {
            return content == null ? "" : content;
        }
        return content.replace("assets/", assetBase + "assets/");
    }

    private String upper(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().toUpperCase(Locale.ROOT);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("导入数据无法序列化");
        }
    }

    private Map<String, Object> previewResult(
            String batchId,
            String originalName,
            String assetBase,
            ImportReport report
    ) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchId", batchId);
        result.put("originalName", originalName);
        result.put("valid", report.valid());
        result.put("questionSetCount", report.questionSetCount());
        result.put("questionCount", report.questionCount());
        result.put("errors", report.errors());
        result.put("warnings", report.warnings());
        result.put("assetBasePath", assetBase);
        return result;
    }

    private String stringValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value == null ? "" : String.valueOf(value);
    }

    private LocalDateTime dateTimeValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        return null;
    }

    public record ImportPayload(List<ImportSet> sets, List<ImportQuestion> questions) {}

    public record ImportSet(
            String questionSetCode,
            String courseCode,
            String chapterCode,
            String title,
            String mode,
            int drawCount,
            int passScore,
            int sortOrder
    ) {}

    public record ImportQuestion(
            String questionCode,
            String questionSetCode,
            String courseCode,
            String chapterCode,
            String questionType,
            String stem,
            String optionA,
            String optionB,
            String optionC,
            String optionD,
            String correctAnswer,
            String explanation,
            int difficulty,
            int experience,
            String knowledgePoints,
            int sortOrder
    ) {}

    public record ImportIssue(String sheet, int row, String field, String message) {}

    public record ImportReport(
            boolean valid,
            int questionSetCount,
            int questionCount,
            List<ImportIssue> errors,
            List<ImportIssue> warnings
    ) {}
}
