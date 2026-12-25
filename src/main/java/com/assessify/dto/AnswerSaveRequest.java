package com.assessify.dto;

/**
 * Body of an answer autosave request. Client supplied score fields are not part of this contract,
 * so they can never reach the grading engine.
 */
public record AnswerSaveRequest(long questionId, Long optionId, long revision) {
}
