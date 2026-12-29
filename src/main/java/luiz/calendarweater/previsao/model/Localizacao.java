package luiz.calendarweater.previsao.model;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record Localizacao(
        @NotBlank @Size(max = 150) @Pattern(regexp = "[^\\x00]*") String cidade,
        @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String estado,
        @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String pais,
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @NotBlank @Size(max = 64) String fusoHorario) {}
