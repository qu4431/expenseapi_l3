package org.example.expenseapi.controller;

import jakarta.validation.Valid;
import org.example.expenseapi.dto.*;
import org.example.expenseapi.model.Category;
import org.example.expenseapi.model.Currency;
import org.example.expenseapi.model.Record;
import org.example.expenseapi.model.User;
import org.example.expenseapi.repository.CategoryRepository;
import org.example.expenseapi.repository.CurrencyRepository;
import org.example.expenseapi.repository.RecordRepository;
import org.example.expenseapi.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@RestController
public class ExpenseController {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final RecordRepository recordRepository;
    private final CurrencyRepository currencyRepository;

    public ExpenseController(
            UserRepository userRepository,
            CategoryRepository categoryRepository,
            RecordRepository recordRepository,
            CurrencyRepository currencyRepository
    ) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.recordRepository = recordRepository;
        this.currencyRepository = currencyRepository;
    }

    @GetMapping("/currency")
    public List<CurrencyResponse> getCurrencies() {
        return currencyRepository.findAll().stream()
                .map(CurrencyResponse::from)
                .toList();
    }

    @PostMapping("/currency")
    public ResponseEntity<CurrencyResponse> createCurrency(@Valid @RequestBody CurrencyRequest body) {
        String normalizedCode = body.code().trim().toUpperCase(Locale.ROOT);
        if (currencyRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Currency with code '" + normalizedCode + "' already exists");
        }
        Currency saved = currencyRepository.save(new Currency(normalizedCode, body.rate()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CurrencyResponse.from(saved));
    }

    @DeleteMapping("/currency/{currencyId}")
    public ResponseEntity<Void> deleteCurrency(@PathVariable Long currencyId) {
        if (!currencyRepository.existsById(currencyId)) {
            return ResponseEntity.notFound().build();
        }
        currencyRepository.deleteById(currencyId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users")
    public List<UserResponse> getUsers() {
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<UserResponse> getUser(@PathVariable Long userId) {
        return userRepository.findById(userId)
                .map(u -> ResponseEntity.ok(UserResponse.from(u)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/user")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserRequest body) {
        Currency defaultCurrency = null;
        if (body.defaultCurrencyId() != null) {
            defaultCurrency = currencyRepository.findById(body.defaultCurrencyId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Default currency not found"));
        }
        User saved = userRepository.save(new User(body.name().trim(), defaultCurrency));
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(saved));
    }

    @DeleteMapping("/user/{userId}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long userId) {
        if (!userRepository.existsById(userId)) {
            return ResponseEntity.notFound().build();
        }
        userRepository.deleteById(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/category")
    public List<CategoryResponse> getCategories() {
        return categoryRepository.findAll().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @PostMapping("/category")
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CategoryRequest body) {
        Category saved = categoryRepository.save(new Category(body.name().trim()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CategoryResponse.from(saved));
    }

    @DeleteMapping("/category/{categoryId}")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            return ResponseEntity.notFound().build();
        }
        categoryRepository.deleteById(categoryId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/record")
    public ResponseEntity<RecordResponse> createRecord(@Valid @RequestBody RecordRequest body) {
        User user = userRepository.findById(body.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Category category = categoryRepository.findById(body.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        Currency currency;
        if (body.currencyCode() != null && !body.currencyCode().isBlank()) {
            currency = currencyRepository.findByCodeIgnoreCase(body.currencyCode().trim())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Currency '" + body.currencyCode().trim() + "' not found"
                    ));
        } else if (user.getDefaultCurrency() != null) {
            currency = user.getDefaultCurrency();
        } else {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Currency code is not provided and user has no default currency set"
            );
        }

        Instant timestamp = body.createdAt() != null ? body.createdAt() : Instant.now();
        Record saved = recordRepository.save(new Record(user, category, currency, timestamp, body.amount()));
        return ResponseEntity.status(HttpStatus.CREATED).body(RecordResponse.from(saved));
    }

    @GetMapping("/record/{recordId}")
    public ResponseEntity<RecordResponse> getRecord(@PathVariable Long recordId) {
        return recordRepository.findById(recordId)
                .map(r -> ResponseEntity.ok(RecordResponse.from(r)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/record/{recordId}")
    public ResponseEntity<Void> deleteRecord(@PathVariable Long recordId) {
        if (!recordRepository.existsById(recordId)) {
            return ResponseEntity.notFound().build();
        }
        recordRepository.deleteById(recordId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/record")
    public List<RecordResponse> getRecords(
            @RequestParam(name = "user_id", required = false) Long userId,
            @RequestParam(name = "category_id", required = false) Long categoryId
    ) {
        if (userId == null && categoryId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration"
            );
        }

        List<Record> found;
        if (userId != null && categoryId != null) {
            found = recordRepository.findByUserIdAndCategoryId(userId, categoryId);
        } else if (userId != null) {
            found = recordRepository.findByUserId(userId);
        } else {
            found = recordRepository.findByCategoryId(categoryId);
        }

        return found.stream().map(RecordResponse::from).toList();
    }
}