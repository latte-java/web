---
paths:
  - "src/test/**/*.java"
---

# Testing

## Use case comment

Every test method starts with a `// Use case: <use case>` comment as the first line of its body. The comment says what the test exercises and the outcome it expects, in plain sentences.

- Describe the behavior the test verifies. Do not paraphrase the method name.
- Include the expected outcome: the status, value, header, or exception the test asserts.
- Wrap at 120 columns. Continuation lines are ordinary `//` comment lines with no extra indent.
- One comment per test. If the test would otherwise open with a comment stating its intent, write that intent as the use case rather than adding a second comment.

### Example

```java
// Wrong
@Test(expectedExceptions = IllegalStateException.class)
public void hostPrefixRejectsSecureFalse() {
  Cookies.newInstance().write("__Host-session", "v").secure(false).to(new HTTPRequest(), new HTTPResponse());
}

// Wrong
@Test(expectedExceptions = IllegalStateException.class)
public void hostPrefixRejectsSecureFalse() {
  // Use case: Host prefix rejects secure false.
  Cookies.newInstance().write("__Host-session", "v").secure(false).to(new HTTPRequest(), new HTTPResponse());
}

// Right
@Test(expectedExceptions = IllegalStateException.class)
public void hostPrefixRejectsSecureFalse() {
  // Use case: A __Host- cookie must be Secure. An explicit secure(false) throws rather than being silently
  // overridden.
  Cookies.newInstance().write("__Host-session", "v").secure(false).to(new HTTPRequest(), new HTTPResponse());
}
```

### Why

The method name says which case a test covers. The use case comment says why that case matters and what correct behavior looks like, so a reader can judge a failing test without reverse-engineering its assertions.
