package com.example.mc_servidor;

import android.content.Context;

import com.android.volley.RequestQueue;
import com.android.volley.toolbox.Volley;

public class ConfiguracionAPI {

    // URL base del servidor Node (¡con barra final!)
    public static final String BASE_URL = "http://dam2.colexio-karbo.com:6040/";

    // Endpoints HTTP
    public static final String URL_PRODUCTOS = BASE_URL + "api/productos";
    public static final String URL_PEDIDOS = BASE_URL + "api/pedidos";

    // Cola única de Volley para toda la app
    private static RequestQueue cola;

    public static RequestQueue getCola(Context context) {
        if (cola == null) {
            // getApplicationContext() para no retener la Activity
            cola = Volley.newRequestQueue(context.getApplicationContext());
        }
        return cola;
    }
}