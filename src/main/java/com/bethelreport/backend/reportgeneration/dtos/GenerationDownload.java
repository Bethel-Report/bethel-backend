package com.bethelreport.backend.reportgeneration.dtos;

import com.bethelreport.backend.reportgeneration.entities.GenerationFormat;

public record GenerationDownload(byte[] content, GenerationFormat format) {
}
