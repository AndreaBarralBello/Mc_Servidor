package com.example.mc_servidor;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class BaseDatosPedido extends SQLiteOpenHelper {

    private static final String BD_NOMBRE = "mostaza_burger.db";
    private static final int BD_VERSION = 3;
    private static final String TABLA = "pedido_items";

    public BaseDatosPedido(Context context) {
        super(context != null ? context.getApplicationContext() : null, BD_NOMBRE, null, BD_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLA + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "nombre TEXT, " +
                "precio REAL, " +
                "opciones TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLA);
        onCreate(db);
    }

    @Override
    public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLA);
        onCreate(db);
    }

    public boolean insertarProducto(String nombre, double precio, String opciones) {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            onCreate(db);
            ContentValues cv = new ContentValues();
            cv.put("nombre", nombre != null ? nombre : "Producto");
            cv.put("precio", precio);
            cv.put("opciones", opciones != null ? opciones : "");
            long fila = db.insert(TABLA, null, cv);
            return fila != -1;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        } finally {
            if (db != null && db.isOpen()) {
                db.close();
            }
        }
    }

    public double obtenerTotal() {
        double total = 0;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT precio FROM " + TABLA, null);
        while (c.moveToNext()) { total += c.getDouble(0); }
        c.close();
        db.close();
        return total;
    }

    public List<String> obtenerProductosTexto() {
        List<String> lista = new ArrayList<>();
        SQLiteDatabase db = null;
        Cursor c = null;
        try {
            db = getReadableDatabase();
            onCreate(db);
            c = db.rawQuery("SELECT nombre, precio, opciones FROM " + TABLA, null);

            while (c.moveToNext()) {
                String nombre = c.getString(0);
                double precio = c.getDouble(1);
                String opciones = c.getString(2);
                String linea = nombre + " - " + precio + " €";
                if (opciones != null && !opciones.isEmpty()) {
                    linea = linea + " (" + opciones + ")";
                }
                lista.add(linea);
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (c != null) {
                c.close();
            }
            if (db != null && db.isOpen()) {
                db.close();
            }
        }
        return lista;
    }

    public void vaciarPedido() {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            onCreate(db);
            db.delete(TABLA, null, null);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (db != null && db.isOpen()) {
                db.close();
            }
        }
    }
}