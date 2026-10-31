package <BASE_PACKAGE>.infrastructure.adapter.in.web.dto;

import <BASE_PACKAGE>.domain.exceptions.DomainError;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErrorDetail implements Serializable {

  @Serial
  private static final long serialVersionUID = 1L;

  @JsonProperty("code")
  private String code;

  @JsonProperty("description")
  private String description;

  @JsonProperty("field")
  private String field;

  public static ErrorDetail of(String code, String description, String field) {
    return new ErrorDetail(code, description, field);
  }

  public static ErrorDetail from(DomainError error) {
    return new ErrorDetail(error.code(), error.description(), error.field());
  }
}
