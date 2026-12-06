/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.test;

import module java.base;
import module org.lattejava.web;
import module org.testng;

import org.lattejava.json.*;
import org.lattejava.web.test.json.*;
import org.lattejava.web.tests.test.internal.*;

import static org.testng.Assert.*;

@Test
public class JSONBodyAsserterTest {
  @Test
  public void equalToObject_failsOnDifferentValue() {
    // Use case: The body has name Jane and the expected Map has name Bob. equalTo(Object) fails with "JSON body does
    // not match".
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    expectAssertionError(() -> asserter.equalTo(Map.of("name", "Bob")),
        "JSON body does not match");
  }

  @Test
  public void equalToObject_listMatchesArrayInAnyOrder() {
    // Use case: A JSON array body is compared to a Java List. By default the same elements match in any order, and a
    // list of the same size with one different element fails.
    var asserter = asserterFor("""
        [1, 2, 3]
        """);

    asserter.equalTo(List.of(1, 2, 3));
    asserter.equalTo(List.of(3, 2, 1));

    // Different content still fails (size matches but elements differ).
    expectAssertionError(() -> asserter.equalTo(List.of(1, 2, 4)),
        "JSON body does not match");
  }

  @Test
  public void equalToObject_annotated() {
    // Use case: The body is compared to a @JSON-annotated record by parsing it with the record's generated fromJSON
    // function. An equal record passes and one with a different age fails with "JSON did not match the expected
    // object".
    var asserter = asserterFor("""
        {"name": "John", "age": 42}
        """);

    asserter.equalTo(TestAnnotated::fromJSON, new TestAnnotated("John", 42));
    expectAssertionError(() -> asserter.equalTo(TestAnnotated::fromJSON, new TestAnnotated("John", 43)),
        "JSON did not match the expected object");
  }

  @Test
  public void equalToObject_listOfPOJOsOrderInsensitive() {
    // Use case: A JSON array of objects is compared to a List of POJOs supplied in the opposite order. Arrays compare
    // as multisets by default, so the assertion passes.
    var asserter = asserterFor("""
        [
          { "city": "Boulder", "zip": "80301" },
          { "city": "Denver",  "zip": "80202" }
        ]
        """);

    // POJOs supplied in the opposite order from the JSON. Since arrays compare as multisets, this still matches.
    asserter.equalTo(List.of(
        new POJOAddress("Denver", "80202"),
        new POJOAddress("Boulder", "80301")));
  }

  @Test
  public void equalToObject_mapMatchesObject() {
    // Use case: A JSON object body is compared to a Map.of whose iteration order is unspecified. Object equality
    // ignores key order, so the assertion passes.
    var asserter = asserterFor("""
        { "name": "Jane", "age": 33 }
        """);

    // Map.of order is unspecified, but JSON object equality ignores key order so this still passes.
    asserter.equalTo(Map.of("name", "Jane", "age", 33));
  }

  @Test
  public void equalToObject_nestedMapAndListReorderedKeys() {
    // Use case: The expected value is a tree of nested Maps and a List whose inner maps were built in a different key
    // order than the body. The assertion still passes.
    var asserter = asserterFor("""
        {
          "user": {
            "id": 7,
            "tags": ["admin", "user"],
            "profile": {
              "name": "Jane",
              "email": "jane@example.com"
            }
          }
        }
        """);

    // Build the expected tree with deliberately-different insertion order on the inner objects.
    var profile = new LinkedHashMap<String, Object>();
    profile.put("email", "jane@example.com");
    profile.put("name", "Jane");
    var user = new LinkedHashMap<String, Object>();
    user.put("profile", profile);
    user.put("tags", List.of("admin", "user"));
    user.put("id", 7);
    asserter.equalTo(Map.of("user", user));
  }

  @Test
  public void equalToObject_nestedPOJO() {
    // Use case: A POJO with a nested POJO field is compared to a body whose keys appear in a different order than the
    // fields are declared. The assertion passes.
    var asserter = asserterFor("""
        {
          "address": { "city": "Boulder", "zip": "80301" },
          "name": "Jane",
          "age": 33
        }
        """);

    // Order of POJO fields is irrelevant — JSON object equality ignores key order.
    asserter.equalTo(new POJOUser("Jane", 33, new POJOAddress("Boulder", "80301")));
  }

  @Test
  public void equalToObject_nestedRecord() {
    // Use case: A record that contains another record is compared to a body with the same values, where the nested
    // object's keys are reordered. The assertion passes.
    var asserter = asserterFor("""
        {
          "name": "Jane",
          "age": 33,
          "address": { "zip": "80301", "city": "Boulder" }
        }
        """);

    asserter.equalTo(new TestUser("Jane", 33, new TestAddress("Boulder", "80301")));
  }

  @Test
  public void equalToObject_nullForJSONNull() {
    // Use case: The body is the JSON literal null. A Java null passed through the Object overload matches it.
    var asserter = asserterFor("null");
    // Cast to Object so this routes to equalTo(Object), not the String overload (which would treat null as a JSON
    // document literal).
    asserter.equalTo((Object) null);
  }

  @Test
  public void equalToObject_pojoFailsForDifferentValues() {
    // Use case: The body holds one address and the expected POJO holds a different city and zip. equalTo fails with
    // "JSON body does not match".
    var asserter = asserterFor("""
        { "city": "Boulder", "zip": "80301" }
        """);

    expectAssertionError(() -> asserter.equalTo(new POJOAddress("Denver", "80202")),
        "JSON body does not match");
  }

  @Test
  public void equalToObject_pojoMatchesJSONIgnoringKeyOrder() {
    // Use case: The POJO declares its fields as (city, zip) and the body has the keys as (zip, city). The assertion
    // passes.
    var asserter = asserterFor("""
        { "zip": "80301", "city": "Boulder" }
        """);

    // POJO fields are declared (city, zip); JSON has them in (zip, city) order. Should still match.
    asserter.equalTo(new POJOAddress("Boulder", "80301"));
  }

  @Test
  public void equalToObject_primitiveMatchesScalar() {
    // Use case: The body is a bare JSON scalar. A number, a string and a boolean each match the equivalent Java value
    // passed to the Object overload.
    asserterFor("42").equalTo(42);
    // Cast steers the call to equalTo(Object); without it the String overload tries to parse "hello" as raw JSON.
    asserterFor("\"hello\"").equalTo((Object) "hello");
    asserterFor("true").equalTo(true);
  }

  @Test
  public void equalToObject_recordFailsForDifferentValues() {
    // Use case: The body holds one address and the expected record holds a different city and zip. equalTo fails with
    // "JSON body does not match".
    var asserter = asserterFor("""
        { "city": "Boulder", "zip": "80301" }
        """);

    expectAssertionError(() -> asserter.equalTo(new TestAddress("Denver", "80202")),
        "JSON body does not match");
  }

  @Test
  public void equalToObject_recordIgnoresJSONKeyOrder() {
    // Use case: The record components are (city, zip) and the body has the keys in the opposite order. The assertion
    // passes.
    var asserter = asserterFor("""
        { "zip": "80301", "city": "Boulder" }
        """);

    asserter.equalTo(new TestAddress("Boulder", "80301"));
  }

  @Test
  public void equalToObject_recordMatchesJSON() {
    // Use case: A flat record is compared to a body with the same keys and values. The assertion passes.
    var asserter = asserterFor("""
        { "city": "Boulder", "zip": "80301" }
        """);

    asserter.equalTo(new TestAddress("Boulder", "80301"));
  }

  @Test
  public void equalToObject_recordWithListOfRecordsOrderInsensitive() {
    // Use case: A record holds a List of records supplied in the reverse order of the body's items array. Arrays
    // compare as multisets by default, so the assertion passes.
    var asserter = asserterFor("""
        {
          "id": "ord-1",
          "items": [
            { "sku": "A", "quantity": 1 },
            { "sku": "B", "quantity": 2 }
          ]
        }
        """);

    // Items supplied in reverse order; multiset semantics make this pass.
    asserter.equalTo(new TestOrder("ord-1", List.of(new TestItem("B", 2), new TestItem("A", 1))));
  }

  @Test
  public void equalToObject_recordWithReorderedNestedFields() {
    // Use case: The body orders both its top-level keys and its nested address keys differently than the record
    // components. The assertion passes.
    var asserter = asserterFor("""
        {
          "address": { "zip": "80301", "city": "Boulder" },
          "age": 33,
          "name": "Jane"
        }
        """);

    asserter.equalTo(new TestUser("Jane", 33, new TestAddress("Boulder", "80301")));
  }

  @Test
  public void equalTo_arrayDuplicatesUseMultisetSemantics() {
    // Use case: The body array holds a duplicate, [1, 1, 2]. Any ordering of those same elements matches, and [1, 2, 2]
    // fails because the element counts differ even though the size is the same.
    var asserter = asserterFor("""
        { "values": [1, 1, 2] }
        """);

    // Same multiset (one 2 and two 1s, regardless of order).
    asserter.equalTo("""
        { "values": [1, 2, 1] }
        """);
    asserter.equalTo("""
        { "values": [2, 1, 1] }
        """);

    // Different multiset: same size, but counts differ.
    expectAssertionError(() -> asserter.equalTo("""
        { "values": [1, 2, 2] }
        """), "JSON body does not match");
  }

  @Test
  public void equalTo_arrayOrderIgnored() {
    // Use case: With the default unordered arrays setting, the expected JSON matches with its array in the same order
    // or reversed. An array with one different element fails.
    var asserter = asserterFor("""
        { "tags": ["a", "b", "c"] }
        """);

    // Original order matches.
    asserter.equalTo("""
        { "tags": ["a", "b", "c"] }
        """);

    // Reversed order also matches because arrays are compared as multisets.
    asserter.equalTo("""
        { "tags": ["c", "b", "a"] }
        """);

    // A truly different multiset still fails.
    expectAssertionError(() -> asserter.equalTo("""
        { "tags": ["a", "b", "d"] }
        """), "JSON body does not match");
  }

  @Test
  public void equalTo_arraySizeMismatchFails() {
    // Use case: The body array has three elements and the expected array has only the first two. equalTo fails with
    // "JSON body does not match".
    var asserter = asserterFor("""
        { "values": [1, 2, 3] }
        """);

    expectAssertionError(() -> asserter.equalTo("""
        { "values": [1, 2] }
        """), "JSON body does not match");
  }

  @Test
  public void equalTo_deeplyNestedReorderedKeys() {
    // Use case: The expected JSON reorders the keys at every nesting level, including inside the objects of an array.
    // The assertion passes.
    var asserter = asserterFor("""
        {
          "user": {
            "id": 42,
            "profile": {
              "email": "user@example.com",
              "name": "Jane",
              "addresses": [
                { "city": "Boulder", "zip": "80301" },
                { "city": "Denver",  "zip": "80202" }
              ]
            }
          }
        }
        """);

    asserter.equalTo("""
        {
          "user": {
            "profile": {
              "addresses": [
                { "zip": "80301", "city": "Boulder" },
                { "zip": "80202", "city": "Denver" }
              ],
              "name": "Jane",
              "email": "user@example.com"
            },
            "id": 42
          }
        }
        """);
  }

  @Test
  public void equalTo_differentValueFails() {
    // Use case: The body and the expected JSON differ in one string value. equalTo fails with a message that starts
    // "JSON body does not match - expected [".
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    expectAssertionError(() -> asserter.equalTo("""
        { "name": "John" }
        """), "JSON body does not match - expected [");
  }

  @Test
  public void equalTo_extraKeyFails() {
    // Use case: The body has a key that the expected JSON lacks. equalTo fails with "JSON body does not match" because
    // extra keys are not tolerated.
    var asserter = asserterFor("""
        { "a": 1, "b": 2 }
        """);

    expectAssertionError(() -> asserter.equalTo("""
        { "a": 1 }
        """), "JSON body does not match");
  }

  @Test
  public void equalTo_ignoresKeyOrder() {
    // Use case: The expected JSON lists the same three keys in a different order than the body. The assertion passes.
    var asserter = asserterFor("""
        { "a": 1, "b": 2, "c": 3 }
        """);

    asserter.equalTo("""
        { "c": 3, "a": 1, "b": 2 }
        """);
  }

  @Test
  public void equalTo_ignoresWhitespace() {
    // Use case: The body is compact JSON and the expected JSON is pretty-printed across several lines. The assertion
    // passes.
    var asserter = asserterFor("""
        {"a":1,"b":[1,2,3]}
        """);

    asserter.equalTo("""
        {
          "a" : 1,
          "b" : [ 1, 2, 3 ]
        }
        """);
  }

  @Test
  public void equalTo_invalidActualJSONFails() {
    // Use case: The response body is not valid JSON. equalTo fails with "Could not parse [body] as JSON".
    var asserter = new JSONBodyAsserter();
    asserter.body("{ this is not json".getBytes(StandardCharsets.UTF_8));

    expectAssertionError(() -> asserter.equalTo("{}"), "Could not parse [body] as JSON");
  }

  @Test
  public void equalTo_invalidExpectedJSONFails() {
    // Use case: The expected string passed to equalTo is not valid JSON. It fails with "Could not parse [expected] as
    // JSON".
    var asserter = asserterFor("{}");

    expectAssertionError(() -> asserter.equalTo("not json"), "Could not parse [expected] as JSON");
  }

  @Test
  public void equalTo_nestedArraysReorderedAtEveryLevel() {
    // Use case: The expected JSON reorders the outer array of objects and also the member array inside each object. The
    // assertion passes because unordered comparison applies at every level.
    var asserter = asserterFor("""
        {
          "groups": [
            { "name": "admins", "members": [1, 2, 3] },
            { "name": "users",  "members": [4, 5, 6] }
          ]
        }
        """);

    // Outer array reordered, member arrays inside each object also reordered.
    asserter.equalTo("""
        {
          "groups": [
            { "name": "users",  "members": [6, 5, 4] },
            { "name": "admins", "members": [3, 1, 2] }
          ]
        }
        """);
  }

  @Test
  public void equalTo_nullBodyFails() {
    // Use case: The asserter is bound to a null body. equalTo fails with "JSON body for [body] is null".
    var asserter = new JSONBodyAsserter();
    asserter.body(null);

    expectAssertionError(() -> asserter.equalTo("{}"), "JSON body for [body] is null");
  }

  @Test
  public void equalTo_numericTypesAreCompared() {
    // Use case: The body holds the integer 1. It matches an expected 1 and fails against 1.0 because an integer never
    // equals a float.
    var asserter = asserterFor("""
        { "n": 1 }
        """);

    asserter.equalTo("""
        { "n": 1 }
        """);

    // JSON types are compared strictly, so an integer never equals a float.
    expectAssertionError(() -> asserter.equalTo("""
        { "n": 1.0 }
        """), "JSON body does not match");
  }

  @Test
  public void hasElement_arrayIndex() {
    // Use case: A JSON Pointer addresses array elements by index. Indexes 0 and 2 of a three element array are present,
    // and index 3 fails with a missing element message that names the pointer.
    var asserter = asserterFor("""
        { "items": ["red", "green", "blue"] }
        """);

    asserter.hasElement("/items/0")
            .hasElement("/items/2");

    expectAssertionError(() -> asserter.hasElement("/items/3"),
        "JSON body is missing element at pointer [/items/3]");
  }

  @Test
  public void hasElement_nestedPointer() {
    // Use case: Pointers walk through nested objects and an array. Every level from /user down to /user/addresses/0/zip
    // is present, and the calls chain.
    var asserter = asserterFor("""
        {
          "user": {
            "addresses": [
              { "city": "Boulder", "zip": "80301" }
            ]
          }
        }
        """);

    asserter.hasElement("/user")
            .hasElement("/user/addresses")
            .hasElement("/user/addresses/0")
            .hasElement("/user/addresses/0/city")
            .hasElement("/user/addresses/0/zip");
  }

  @Test
  public void hasElement_nullValueIsPresent() {
    // Use case: A key whose value is JSON null still counts as a present element.
    var asserter = asserterFor("""
        { "deleted": null }
        """);

    asserter.hasElement("/deleted");
  }

  @Test
  public void hasElement_pointerEscapes() {
    // Use case: The body has keys that contain ~ and /. Pointers that encode them as ~0 and ~1 per RFC 6901 find both
    // elements.
    var asserter = asserterFor("""
        {
          "weird~name": 1,
          "path/with/slash": 2
        }
        """);

    asserter.hasElement("/weird~0name")
            .hasElement("/path~1with~1slash");
  }

  @Test
  public void hasElement_simplePointer() {
    // Use case: Single segment pointers find the top-level keys of an object, and the calls chain.
    var asserter = asserterFor("""
        { "name": "Jane", "age": 33 }
        """);

    asserter.hasElement("/name")
            .hasElement("/age");
  }

  @Test
  public void hasElement_throwsForMissingPath() {
    // Use case: The pointer names a key that is absent from the body. hasElement fails with "JSON body is missing
    // element at pointer [/missing]".
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    expectAssertionError(() -> asserter.hasElement("/missing"),
        "JSON body is missing element at pointer [/missing]");
  }

  @Test
  public void hasNoElement_succeedsForMissingPath() {
    // Use case: hasNoElement passes for a key that is absent and for a pointer that descends below a string value.
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    asserter.hasNoElement("/missing")
            .hasNoElement("/name/typo");
  }

  @Test
  public void hasNoElement_throwsForExistingPath() {
    // Use case: The pointer names a key that exists. hasNoElement fails with "JSON body unexpectedly contains element
    // at pointer [/name]".
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    expectAssertionError(() -> asserter.hasNoElement("/name"),
        "JSON body unexpectedly contains element at pointer [/name]");
  }

  @Test
  public void hasValueObject_booleanMatches() {
    // Use case: The value at the pointer is the JSON boolean true. hasValue with a Java true passes and with false
    // fails with a message that names the pointer.
    var asserter = asserterFor("""
        { "active": true }
        """);

    asserter.hasValue("/active", true);

    expectAssertionError(() -> asserter.hasValue("/active", false),
        "JSON value at pointer [/active] does not match");
  }

  @Test
  public void hasValueObject_chainsAcrossPointers() {
    // Use case: Typed hasValue calls chain across several pointers into nested objects and array elements, matching an
    // int and two strings.
    var asserter = asserterFor("""
        {
          "user": {
            "id": 7,
            "addresses": [
              { "city": "Boulder", "zip": "80301" },
              { "city": "Denver",  "zip": "80202" }
            ]
          }
        }
        """);

    asserter.hasValue("/user/id", 7)
            .hasValue("/user/addresses/0/city", "Boulder")
            .hasValue("/user/addresses/1/zip", "80202");
  }

  @Test
  public void hasValueObject_doubleMatches() {
    // Use case: The value at the pointer is the JSON number 9.99. hasValue with the Java double 9.99 passes.
    var asserter = asserterFor("""
        { "price": 9.99 }
        """);

    asserter.hasValue("/price", 9.99);
  }

  @Test
  public void hasValueObject_intMatches() {
    // Use case: The value at the pointer is the JSON number 33. hasValue with the int 33 passes and with 34 fails with
    // a message that names the pointer.
    var asserter = asserterFor("""
        { "age": 33 }
        """);

    asserter.hasValue("/age", 33);

    expectAssertionError(() -> asserter.hasValue("/age", 34),
        "JSON value at pointer [/age] does not match");
  }

  @Test
  public void hasValueObject_nullMatchesExplicitNull() {
    // Use case: The value at the pointer is an explicit JSON null. hasValue with a Java null on the Object overload
    // passes.
    var asserter = asserterFor("""
        { "deleted": null }
        """);

    // Cast to Object so the call routes to the Object overload (otherwise null picks the more-specific String overload).
    asserter.hasValue("/deleted", (Object) null);
  }

  @Test
  public void hasValueObject_nullMatchesMissingPointer() {
    // Use case: The pointer names a key that is absent. The Object overload treats it as null, so an expected null
    // passes and an expected string fails with a message that names the pointer.
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    asserter.hasValue("/missing", (Object) null);

    expectAssertionError(() -> asserter.hasValue("/missing", (Object) "Jane"),
        "JSON value at pointer [/missing] does not match");
  }

  @Test
  public void hasValueObject_strictTypedComparison() {
    // Use case: The value at the pointer is the number 33 and the expected value is the string "33" passed through the
    // Object overload. That overload compares JSON types strictly, so it fails with a message that names the pointer.
    var asserter = asserterFor("""
        { "age": 33 }
        """);

    expectAssertionError(() -> asserter.hasValue("/age", (Object) "33"),
        "JSON value at pointer [/age] does not match");
  }

  @Test
  public void hasValueObject_stringRoutesToStringOverload() {
    // Use case: A String literal argument dispatches to the more specific String overload, which compares the text form
    // of the value. The number 33 therefore matches "33".
    var asserter = asserterFor("""
        { "age": 33 }
        """);

    asserter.hasValue("/age", "33");
  }

  @Test
  public void hasValue_booleanAsText() {
    // Use case: The String overload compares the text form of the value. A JSON true matches "true" and fails against
    // "false" with a message that names the pointer.
    var asserter = asserterFor("""
        { "active": true }
        """);

    asserter.hasValue("/active", "true");

    expectAssertionError(() -> asserter.hasValue("/active", "false"),
        "JSON value at pointer [/active] does not match");
  }

  @Test
  public void hasValue_chainsAcrossPointers() {
    // Use case: String hasValue calls chain across several pointers into nested objects and array elements, matching a
    // number by its text form and two strings.
    var asserter = asserterFor("""
        {
          "user": {
            "id": 7,
            "addresses": [
              { "city": "Boulder", "zip": "80301" },
              { "city": "Denver",  "zip": "80202" }
            ]
          }
        }
        """);

    asserter.hasValue("/user/id", "7")
            .hasValue("/user/addresses/0/city", "Boulder")
            .hasValue("/user/addresses/1/zip", "80202");
  }

  @Test
  public void hasValue_missingPointerActsAsNull() {
    // Use case: The pointer names a key that is absent. The String overload treats it as null, so an expected null
    // passes and an expected "Jane" fails with a message that names the pointer.
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    asserter.hasValue("/missing", null);

    expectAssertionError(() -> asserter.hasValue("/missing", "Jane"),
        "JSON value at pointer [/missing] does not match");
  }

  @Test
  public void hasValue_nullJSONValueIsNull() {
    // Use case: The value at the pointer is an explicit JSON null. hasValue with a null String passes.
    var asserter = asserterFor("""
        { "deleted": null }
        """);

    asserter.hasValue("/deleted", null);
  }

  @Test
  public void hasValue_numberAsText() {
    // Use case: The value at the pointer is the JSON number 33. The String overload matches it against the text "33".
    var asserter = asserterFor("""
        { "age": 33 }
        """);

    asserter.hasValue("/age", "33");
  }

  @Test
  public void hasValue_stringExactMatch() {
    // Use case: The value at the pointer is the string Jane. hasValue passes for "Jane" and fails for "Bob" with a
    // message that names the pointer.
    var asserter = asserterFor("""
        { "name": "Jane" }
        """);

    asserter.hasValue("/name", "Jane");

    expectAssertionError(() -> asserter.hasValue("/name", "Bob"),
        "JSON value at pointer [/name] does not match");
  }

  @Test
  public void rebody_clearsCachedTree() {
    // Use case: One asserter is reused for a second response. After body() is called again, pointers resolve against
    // the new payload and the elements of the first payload are gone.
    var asserter = asserterFor("""
        { "first": 1 }
        """);
    asserter.hasElement("/first");

    // Re-binding to a new payload should invalidate the previously parsed tree.
    asserter.body("""
        { "second": 2 }
        """.getBytes(StandardCharsets.UTF_8));
    asserter.hasElement("/second")
            .hasNoElement("/first");
  }

  @Test
  public void unorderedArrays_constructorFalseEnforcesPositional() {
    // Use case: An asserter constructed with unorderedArrays=false compares arrays by position. The same order matches
    // and a reversed array fails with "JSON body does not match".
    var asserter = new JSONBodyAsserter(false);
    asserter.body("""
        { "tags": ["a", "b", "c"] }
        """.getBytes(StandardCharsets.UTF_8));

    // Same order matches.
    asserter.equalTo("""
        { "tags": ["a", "b", "c"] }
        """);

    // Reversed array no longer matches because positional comparison is in effect.
    expectAssertionError(() -> asserter.equalTo("""
        { "tags": ["c", "b", "a"] }
        """), "JSON body does not match");
  }

  @Test
  public void unorderedArrays_defaultIsTrue() {
    // Use case: An asserter built with the no-arg constructor reports unorderedArrays() as true.
    var asserter = new JSONBodyAsserter();
    assertTrue(asserter.unorderedArrays(), "Default should treat arrays as unordered multisets");
  }

  @Test
  public void unorderedArrays_positionalAppliesToHasValue() {
    // Use case: Positional mode also governs hasValue. A List in the same order as the array at the pointer matches and
    // the reversed List fails with a message that names the pointer.
    var asserter = new JSONBodyAsserter(false);
    asserter.body("""
        { "tags": ["a", "b", "c"] }
        """.getBytes(StandardCharsets.UTF_8));

    asserter.hasValue("/tags", List.of("a", "b", "c"));

    // Positional mode rejects the reordered list at the same pointer.
    expectAssertionError(() -> asserter.hasValue("/tags", List.of("c", "b", "a")),
        "JSON value at pointer [/tags] does not match");
  }

  @Test
  public void unorderedArrays_positionalRecursesIntoNestedArrays() {
    // Use case: Positional mode applies to arrays nested inside arrays. The same matrix matches and swapping the
    // elements of one inner array fails with "JSON body does not match".
    var asserter = new JSONBodyAsserter(false);
    asserter.body("""
        { "matrix": [[1, 2], [3, 4]] }
        """.getBytes(StandardCharsets.UTF_8));

    // Same matrix layout matches.
    asserter.equalTo("""
        { "matrix": [[1, 2], [3, 4]] }
        """);

    // Reordering the inner array breaks positional comparison even though sizes match.
    expectAssertionError(() -> asserter.equalTo("""
        { "matrix": [[2, 1], [3, 4]] }
        """), "JSON body does not match");
  }

  @Test
  public void unorderedArrays_settable() {
    // Use case: The unorderedArrays setting is changed on a live asserter. A reversed array matches by default, fails
    // after switching to positional, and matches again after switching back. The getter reflects each change.
    var asserter = asserterFor("""
        { "tags": ["a", "b", "c"] }
        """);

    // Default (unordered): reversed arrays match.
    asserter.equalTo("""
        { "tags": ["c", "b", "a"] }
        """);

    // Switch to positional and the same comparison must now fail.
    asserter.unorderedArrays(false);
    assertFalse(asserter.unorderedArrays(), "Setter should reflect the new value");
    expectAssertionError(() -> asserter.equalTo("""
        { "tags": ["c", "b", "a"] }
        """), "JSON body does not match");

    // Switching back at runtime restores the multiset behavior.
    asserter.unorderedArrays(true);
    asserter.equalTo("""
        { "tags": ["c", "b", "a"] }
        """);
  }

  private JSONBodyAsserter asserterFor(String json) {
    var asserter = new JSONBodyAsserter();
    asserter.body(json.getBytes(StandardCharsets.UTF_8));
    return asserter;
  }

  private void expectAssertionError(Runnable runnable, String expectedMessageFragment) {
    try {
      runnable.run();
      fail("Expected an AssertionError but none was thrown");
    } catch (AssertionError e) {
      String message = e.getMessage();
      assertNotNull(message, "AssertionError message must not be null");
      assertTrue(message.contains(expectedMessageFragment),
          "AssertionError message [" + message + "] does not contain expected fragment ["
              + expectedMessageFragment + "]");
    }
  }

  public static class POJOAddress {
    public String city;
    public String zip;

    public POJOAddress(String city, String zip) {
      this.city = city;
      this.zip = zip;
    }
  }

  public static class POJOUser {
    public POJOAddress address;
    public int age;
    public String name;

    public POJOUser(String name, int age, POJOAddress address) {
      this.name = name;
      this.age = age;
      this.address = address;
    }
  }

  public record TestAddress(String city, String zip) {
  }

  public record TestItem(String sku, int quantity) {
  }

  public record TestOrder(String id, List<TestItem> items) {
  }

  public record TestUser(String name, int age, TestAddress address) {
  }

  @JSON
  public record TestAnnotated(String name, int age) {
    public static TestAnnotated fromJSON(byte[] bytes) {
      return TestAnnotatedJSON.fromJSON(bytes);
    }
  }
}
