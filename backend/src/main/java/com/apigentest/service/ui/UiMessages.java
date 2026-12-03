package com.apigentest.service.ui;

/**
 * UI 执行失败信息整理：把底层异常压成一行可读文本，便于写入 ui_step_result.error_message
 */
public final class UiMessages {

    private UiMessages() {
    }

    /** 取最根因异常的首行信息，避免 Selenium 长堆栈污染报告 */
    public static String rootMessage(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        String message = cursor.getMessage();
        if (message == null || message.isBlank()) {
            return cursor.getClass().getSimpleName();
        }
        return message.split("\n")[0].trim();
    }
}
