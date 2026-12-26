package io.github.codeexplorer430.sinyal.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.domain.MessageBody;
import io.github.codeexplorer430.sinyal.domain.ValidationResult;
import io.github.codeexplorer430.sinyal.storage.FileNotice;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.LoadResult;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Reusable message texts: CRUD with duplicate-name prevention, size limits and recovery on load. */
public final class TemplateBook {

    public static final int MAX_TEMPLATES = 200;
    private static final String SAVE_FAILED = "Templates could not be saved to disk. Until that works, your latest changes last for this "
            + "session only and a deleted template may come back. Sinyal tries again with your next change and when you close it.";

    private final ObservableList<Template> items = FXCollections.observableArrayList();
    private final FileNotice notice = new FileNotice();
    private final JsonFileStore file;
    private final Supplier<String> ids;

    /** In-memory only (tests, or when storage is unavailable). */
    public TemplateBook() {
        this(null);
    }

    public TemplateBook(JsonFileStore file) {
        this(file, () -> "t-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public TemplateBook(JsonFileStore file, Supplier<String> ids) {
        this.file = file;
        this.ids = ids;
    }

    public ObservableList<Template> items() {
        return items;
    }

    /** Last storage problem or recovery note shown in the UI; empty when all is well. */
    public ReadOnlyStringProperty noticeProperty() {
        return notice.textProperty();
    }

    public void dismissNotice() {
        notice.dismiss();
    }

    public void load() {
        if (file == null) {
            return;
        }
        LoadResult result = file.load();
        items.clear();
        if (result.status() == LoadResult.Status.RECOVERED) {
            notice.found(result.note() + " Your templates start empty.");
            return;
        }
        if (result.status() != LoadResult.Status.OK) {
            notice.found(result.note());
            return;
        }
        JsonElement list = result.data().get("templates");
        int leftOut = 0;
        if (list != null && list.isJsonArray()) {
            for (JsonElement e : list.getAsJsonArray()) {
                Template template = e.isJsonObject() ? restore(e.getAsJsonObject()) : null;
                if (template == null || items.size() >= MAX_TEMPLATES) {
                    leftOut++;
                } else {
                    items.add(template);
                }
            }
        } else if (list != null) {
            leftOut = 1;
        }
        notice.found(file.leftOut(leftOut));
    }

    /** Null when it cannot be used. */
    private Template restore(JsonObject o) {
        String id = text(o, "id");
        String name = text(o, "name");
        String body = text(o, "body");
        return !id.isBlank() && checkName(name, null) == null && MessageBody.validate(body).isValid()
                && items.stream().noneMatch(t -> t.id().equals(id)) ? new Template(id, name.strip(), body) : null;
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }

    public ValidationResult<Template> add(String name, String body) {
        return add(name, body, () -> { });
    }

    /** @param onSaved runs once the template is on disk; a failed write sets the notice instead */
    public ValidationResult<Template> add(String name, String body, Runnable onSaved) {
        if (items.size() >= MAX_TEMPLATES) {
            return ValidationResult.fail("You can keep up to " + MAX_TEMPLATES + " templates.");
        }
        String problem = check(name, body, null);
        if (problem != null) {
            return ValidationResult.fail(problem);
        }
        Template template = new Template(ids.get(), name.strip(), body);
        items.add(template);
        return persisted(template, onSaved);
    }

    public ValidationResult<Template> update(String id, String name, String body) {
        return update(id, name, body, () -> { });
    }

    /** @param onSaved as in {@link #add(String, String, Runnable)} */
    public ValidationResult<Template> update(String id, String name, String body, Runnable onSaved) {
        int index = indexOf(id);
        if (index < 0) {
            return ValidationResult.fail("That template no longer exists.");
        }
        String problem = check(name, body, id);
        if (problem != null) {
            return ValidationResult.fail(problem);
        }
        Template template = new Template(id, name.strip(), body);
        items.set(index, template);
        return persisted(template, onSaved);
    }

    /** @param onDeleted runs once the template is gone, on disk either; a failed write sets the notice instead */
    public ValidationResult<Template> delete(String id, Runnable onDeleted) {
        int index = indexOf(id);
        if (index < 0) {
            return ValidationResult.fail("That template no longer exists.");
        }
        Template removed = items.remove(index);
        return persisted(removed, onDeleted);
    }

    /**
     * Takes back a deletion: the same template with its id, at the place it had or as near as the list allows.
     *
     * @param onSaved as in {@link #add(String, String, Runnable)}
     */
    public ValidationResult<Template> putBack(Template deleted, int index, Runnable onSaved) {
        String problem = items.size() >= MAX_TEMPLATES ? "You can keep up to " + MAX_TEMPLATES + " templates."
                : checkName(deleted.name(), null);
        if (problem != null) {
            return ValidationResult.fail(problem);
        }
        items.add(Math.min(index, items.size()), deleted);
        return persisted(deleted, onSaved);
    }

    public Optional<Template> find(String id) {
        return items.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    /** Case-insensitive match on name or text. Empty query returns everything. */
    public List<Template> search(String query) {
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return items.stream().filter(t -> q.isEmpty() || t.name().toLowerCase(Locale.ROOT).contains(q)
                || t.body().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    /** Null when acceptable. */
    public String check(String name, String body, String ownId) {
        String nameProblem = checkName(name, ownId);
        if (nameProblem != null) {
            return nameProblem;
        }
        return MessageBody.validate(body).error();
    }

    private String checkName(String name, String ownId) {
        String text = name == null ? "" : name.strip();
        if (text.isEmpty() || text.length() > Template.MAX_NAME || text.chars().anyMatch(Character::isISOControl)) {
            return "Give the template a name of 1-" + Template.MAX_NAME + " characters.";
        }
        for (Template t : items) {
            if (!t.id().equals(ownId) && t.name().equalsIgnoreCase(text)) {
                return "A template named \"" + text + "\" already exists.";
            }
        }
        return null;
    }

    private int indexOf(String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private ValidationResult<Template> persisted(Template template, Runnable onSaved) {
        if (file == null) {
            onSaved.run();
            return ValidationResult.ok(template);
        }
        JsonArray array = new JsonArray();
        for (Template t : items) {
            JsonObject o = new JsonObject();
            o.addProperty("id", t.id());
            o.addProperty("name", t.name());
            o.addProperty("body", t.body());
            array.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("templates", array);
        file.saveLater(root, List.of(notice::saved, onSaved),
                e -> notice.failed(file.protection().isEmpty() ? SAVE_FAILED : file.protection()));
        return ValidationResult.ok(template);
    }
}
