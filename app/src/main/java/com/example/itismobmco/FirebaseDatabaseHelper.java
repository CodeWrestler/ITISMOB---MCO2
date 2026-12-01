package com.example.itismobmco;

import android.util.Log;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * Helper class providing CRUD (Create, Read, Update, Delete) operations
 * for Firebase Realtime Database.
 */
public class FirebaseDatabaseHelper {

    private static final String TAG = "FirebaseDatabaseHelper";
    private final DatabaseReference databaseReference;

    public FirebaseDatabaseHelper() {
        this.databaseReference = FirebaseDatabase.getInstance().getReference();
    }

    public FirebaseDatabaseHelper(String childPath) {
        this.databaseReference = FirebaseDatabase.getInstance().getReference(childPath);
    }

    public DatabaseReference getReference() {
        return databaseReference;
    }

    // -----------------------------------------------------------------------------------
    // 1. CREATE / WRITE OPERATIONS
    // -----------------------------------------------------------------------------------

    /**
     * Creates a new child node with a unique auto-generated key under the specified path.
     *
     * @param path     The database node path (e.g., "users" or "practices")
     * @param value    Data object or Map to insert
     * @param listener Callback listener for completion (optional, can be null)
     * @return The unique key generated for this new record
     */
    public String create(String path, Object value, DatabaseReference.CompletionListener listener) {
        DatabaseReference newRef = FirebaseDatabase.getInstance().getReference(path).push();
        if (listener != null) {
            newRef.setValue(value, listener);
        } else {
            newRef.setValue(value);
        }
        return newRef.getKey();
    }

    /**
     * Sets or overwrites data at a specific path.
     *
     * @param path     The target node path
     * @param value    Data object or Map to set
     * @param listener Callback listener for completion (optional, can be null)
     */
    public void set(String path, Object value, DatabaseReference.CompletionListener listener) {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference(path);
        if (listener != null) {
            ref.setValue(value, listener);
        } else {
            ref.setValue(value);
        }
    }

    // -----------------------------------------------------------------------------------
    // 2. READ OPERATIONS
    // -----------------------------------------------------------------------------------

    /**
     * Reads data once at the specified path.
     *
     * @param path     The database node path
     * @param listener Callback listener receiving the snapshot
     */
    public void readOnce(String path, ValueEventListener listener) {
        FirebaseDatabase.getInstance().getReference(path).addListenerForSingleValueEvent(listener);
    }

    /**
     * Attaches a real-time listener to observe data changes continuously at the specified path.
     *
     * @param path     The database node path
     * @param listener Callback listener receiving updates whenever data changes
     */
    public void readRealtime(String path, ValueEventListener listener) {
        FirebaseDatabase.getInstance().getReference(path).addValueEventListener(listener);
    }

    // -----------------------------------------------------------------------------------
    // 3. UPDATE OPERATIONS
    // -----------------------------------------------------------------------------------

    /**
     * Updates specific fields at the given node path without overwriting entire object.
     *
     * @param path     The database node path
     * @param updates  Map containing key-value pairs to update
     * @param listener Callback listener for completion (optional, can be null)
     */
    public void update(String path, Map<String, Object> updates, DatabaseReference.CompletionListener listener) {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference(path);
        if (listener != null) {
            ref.updateChildren(updates, listener);
        } else {
            ref.updateChildren(updates);
        }
    }

    // -----------------------------------------------------------------------------------
    // 4. DELETE OPERATIONS
    // -----------------------------------------------------------------------------------

    /**
     * Deletes data at the specified path.
     *
     * @param path     The node path to delete
     * @param listener Callback listener for completion (optional, can be null)
     */
    public void delete(String path, DatabaseReference.CompletionListener listener) {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference(path);
        if (listener != null) {
            ref.removeValue(listener);
        } else {
            ref.removeValue();
        }
    }

    // -----------------------------------------------------------------------------------
    // TEST DATA UTILITY
    // -----------------------------------------------------------------------------------

    /**
     * Pushes sample test data to the Firebase Realtime Database under '/test_connection'
     * and displays a Toast with the result.
     *
     * @param context Activity or Application context to display Toast messages
     */
    public static void pushTestData(android.content.Context context) {
        DatabaseReference testRef = FirebaseDatabase.getInstance().getReference("test_connection");
        Map<String, Object> testData = new HashMap<>();
        testData.put("message", "Hello from ITISMOB MCO!");
        testData.put("timestamp", System.currentTimeMillis());
        testData.put("status", "Firebase Database CRUD configured successfully");

        testRef.setValue(testData, (error, ref) -> {
            if (error != null) {
                Log.e(TAG, "Failed to write test data to Firebase: " + error.getMessage());
                if (context != null) {
                    android.widget.Toast.makeText(context, "Firebase Error: " + error.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                }
            } else {
                Log.d(TAG, "Test data successfully pushed to Firebase at path: /test_connection");
                if (context != null) {
                    android.widget.Toast.makeText(context, "Firebase Success! Test data saved to database.", android.widget.Toast.LENGTH_LONG).show();
                }
            }
        });
    }
}
