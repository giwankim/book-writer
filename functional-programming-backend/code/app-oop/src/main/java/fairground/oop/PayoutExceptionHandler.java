package fairground.oop;

import static fairground.oop.Dollars.format;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PayoutExceptionHandler {
  private static final List<String> FIELDS = List.of("payoutId", "amount", "memo");

  private record FieldProblem(String field, String code) {}

  @ExceptionHandler
  ProblemDetail on(SellerNotFoundException e) {
    var problem = problem(NOT_FOUND, "seller-not-found", "Seller not found");
    problem.setProperty("sellerId", e.sellerId);
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(PayoutIdReusedException e) {
    var problem = problem(CONFLICT, "payout-id-reused", "Payout id reused");
    problem.setProperty("payoutId", e.payoutId);
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(SellerSuspendedException e) {
    var problem = problem(CONFLICT, "seller-suspended", "Seller suspended");
    problem.setProperty("sellerId", e.sellerId);
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(BelowMinimumException e) {
    var problem = problem(UNPROCESSABLE_CONTENT, "below-minimum", "Below minimum");
    problem.setProperty("minimum", format(e.minimum));
    problem.setProperty("requested", format(e.requested));
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(InsufficientBalanceException e) {
    var problem = problem(CONFLICT, "insufficient-balance", "Insufficient balance");
    problem.setProperty("available", format(e.available));
    problem.setProperty("requested", format(e.requested));
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(MonthlyLimitExceededException e) {
    var problem = problem(CONFLICT, "monthly-limit-exceeded", "Monthly limit exceeded");
    problem.setProperty("limit", format(e.limit));
    problem.setProperty("used", format(e.used));
    problem.setProperty("requested", format(e.requested));
    return problem;
  }

  @ExceptionHandler
  ProblemDetail on(MethodArgumentNotValidException e) {
    var problem = problem(BAD_REQUEST, "invalid-request", "Invalid request");
    problem.setProperty("errors", e.getFieldErrors().stream()
        .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
        .sorted(Comparator.comparingInt(error -> FIELDS.indexOf(error.field())))
        .toList());
    return problem;
  }

  private static ProblemDetail problem(HttpStatus status, String type, String title) {
    var problem = ProblemDetail.forStatus(status);
    problem.setType(URI.create("/problems/" + type));
    problem.setTitle(title);
    return problem;
  }
}
