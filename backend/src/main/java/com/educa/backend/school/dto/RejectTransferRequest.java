package com.educa.backend.school.dto;

import jakarta.validation.constraints.Size;

public record RejectTransferRequest(@Size(max = 500) String reason) {
}
