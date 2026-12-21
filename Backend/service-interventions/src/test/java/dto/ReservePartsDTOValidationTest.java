package dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ReservePartsDTOValidationTest {
    private static Validator validator;
    private static jakarta.validation.ValidatorFactory factory;
    @BeforeAll static void createValidator() { factory=Validation.buildDefaultValidatorFactory(); validator=factory.getValidator(); }
    @AfterAll static void closeValidator() { factory.close(); }

    @Test void rejectsEmptyPartsListWith400ValidationConstraint() {
        assertThat(validator.validate(new ReservePartsDTO(List.of()))).isNotEmpty();
    }

    @Test void rejectsZeroQuantityWith400ValidationConstraint() {
        assertThat(validator.validate(new ReservePartsDTO(List.of(new ReservePartsDTO.Item("PIPE-20",0))))).isNotEmpty();
    }
}
