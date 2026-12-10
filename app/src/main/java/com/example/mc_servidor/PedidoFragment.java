package com.example.mc_servidor;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.android.volley.Request;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.JsonObjectRequest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;

import io.socket.client.IO;
import io.socket.client.Socket;
import io.socket.emitter.Emitter;

public class PedidoFragment extends Fragment {

    private static final String TAG = "PedidoFragment";
    private static final String CANAL_ID = "canal_pedido_listo";
    private static final int NOTIF_ID = 1001;

    private TextView tvNumeroPedido, tvImporteTotal, tvEstado, tvLineasPedido;
    private Button btnConfirmar;

    private String idPedido;       // El _id de Mongo (para WebSockets y HTTP)
    private String numPedido;      // El número en milisegundos (para mostrar en pantalla)

    private boolean notificacionMostrada = false;

    private Socket socket;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private WeakReference<View> vistaRef;

    public PedidoFragment() { }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            idPedido = args.getString("id_pedido", "");
            numPedido = args.getString("num_pedido", "");
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View vista = inflater.inflate(R.layout.fragment_pedido, container, false);
        vistaRef = new WeakReference<>(vista);

        tvNumeroPedido = vista.findViewById(R.id.tvNumeroPedido);
        tvImporteTotal = vista.findViewById(R.id.tvImporteTotal);
        tvEstado = vista.findViewById(R.id.tvEstado);
        tvLineasPedido = vista.findViewById(R.id.tvLineasPedido);
        btnConfirmar = vista.findViewById(R.id.btnConfirmarPedido);

        cargarCarritoDesdeSQLite();

        // Comprobamos si el idPedido es nulo o está vacío
        if (idPedido != null && !idPedido.isEmpty()) {
            // Si ya hay ID, es un pedido enviado
            tvNumeroPedido.setText("Pedido Nº: " + numPedido); // Mostramos el número en ms
            if (btnConfirmar != null) btnConfirmar.setVisibility(View.GONE);

            consultarEstadoConVolley(idPedido);
            conectarSocket(idPedido);
        } else {
            // Si no hay ID, es un borrador local
            tvNumeroPedido.setText("Pedido: (Borrador local)");
            tvEstado.setText("Estado: Sin enviar a cocina");

            if (btnConfirmar != null) {
                btnConfirmar.setVisibility(View.VISIBLE);
                btnConfirmar.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        enviarPedidoAMongoDB();
                    }
                });
            }
        }

        return vista;
    }

    private void cargarCarritoDesdeSQLite() {
        Context ctx = getContext();
        if (ctx == null) return;
        BaseDatosPedido bd = new BaseDatosPedido(ctx);
        List<String> lineas = bd.obtenerProductosTexto();

        double total = 0.0;
        try {
            total = bd.obtenerTotal(); // Asegúrate de tener este método en BaseDatosPedido
        } catch (Exception e) { }

        StringBuilder sb = new StringBuilder();
        for (String l : lineas) {
            sb.append("• ").append(l).append("\n");
        }
        if (sb.length() == 0) sb.append("(Carrito vacío)");

        if (tvLineasPedido != null) tvLineasPedido.setText(sb.toString());
        if (tvImporteTotal != null) tvImporteTotal.setText(String.format(Locale.getDefault(), "Total: %.2f €", total));
    }

    private void enviarPedidoAMongoDB() {
        Context ctx = getContext();
        if (ctx == null) return;
        BaseDatosPedido bd = new BaseDatosPedido(ctx);
        List<String> lineas = bd.obtenerProductosTexto();

        if (lineas.isEmpty()) {
            Toast.makeText(ctx, "El carrito está vacío", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            JSONObject body = new JSONObject();
            JSONArray productosArray = new JSONArray();

            for (String linea : lineas) {
                String[] partes = linea.split(" - ");
                String nombre = partes[0];
                double precio = 0.0;
                if (partes.length > 1) {
                    precio = Double.parseDouble(partes[1].replace("€", "").trim());
                }

                JSONObject prodJson = new JSONObject();
                prodJson.put("producto_id", "local");
                prodJson.put("nombre", nombre);
                prodJson.put("precio", precio);
                prodJson.put("cantidad", 1);
                productosArray.put(prodJson);
            }

            body.put("productos", productosArray);
            body.put("precio_total", bd.obtenerTotal());

            JsonObjectRequest peticion = new JsonObjectRequest(
                    Request.Method.POST, ConfiguracionAPI.URL_PEDIDOS, body,
                    new Response.Listener<JSONObject>() {
                        @Override
                        public void onResponse(JSONObject response) {
                            try {
                                // 1. Sacamos los datos de la respuesta del servidor
                                String nuevoId = response.getString("_id");
                                String nuevoNumPedido = response.getString("pedido"); // El tiempo en ms

                                // 2. Vaciamos SQLite
                                BaseDatosPedido bdLocal = new BaseDatosPedido(getContext());
                                bdLocal.vaciarPedido();

                                Toast.makeText(getContext(), "Pedido enviado a cocina", Toast.LENGTH_SHORT).show();

                                // 3. Recargamos el fragment con los dos datos
                                Bundle args = new Bundle();
                                args.putString("id_pedido", nuevoId);
                                args.putString("num_pedido", nuevoNumPedido); // Pasamos el número en ms
                                args.putFloat("importe_total", 0.0f);

                                NavController nav = NavHostFragment.findNavController(PedidoFragment.this);
                                nav.navigate(R.id.nav_pedido, args);

                            } catch (Exception e) {
                                Log.e(TAG, "Error parseando respuesta", e);
                            }
                        }
                    },
                    new Response.ErrorListener() {
                        @Override
                        public void onErrorResponse(VolleyError error) {
                            Toast.makeText(getContext(), "Error de red al enviar", Toast.LENGTH_SHORT).show();
                        }
                    }
            );
            peticion.setTag(TAG);
            ConfiguracionAPI.getCola(ctx).add(peticion);

        } catch (Exception e) {
            Log.e(TAG, "Error creando JSON", e);
        }
    }

    private void consultarEstadoConVolley(String id) {
        JsonObjectRequest peticion = new JsonObjectRequest(
                Request.Method.GET, ConfiguracionAPI.URL_PEDIDOS + "/" + id, null,
                new Response.Listener<JSONObject>() {
                    @Override
                    public void onResponse(JSONObject response) {
                        aplicarEstado(response.optInt("estado", -1));
                    }
                },
                new Response.ErrorListener() {
                    @Override
                    public void onErrorResponse(VolleyError error) { }
                }
        );
        peticion.setTag(TAG);
        ConfiguracionAPI.getCola(requireContext()).add(peticion);
    }

    private void conectarSocket(final String id) {
        try {
            socket = IO.socket(ConfiguracionAPI.BASE_URL);
        } catch (Exception e) { return; }

        socket.on("estado_pedido", new Emitter.Listener() {
            @Override
            public void call(Object... args) {
                if (args == null || args.length == 0) return;
                try {
                    JSONObject pedido = (JSONObject) args[0];
                    if (!pedido.optString("_id", "").equals(id)) return;
                    aplicarEstado(pedido.optInt("estado", -1));
                } catch (Exception e) { }
            }
        });
        socket.connect();
    }

    private void aplicarEstado(final int estado) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!isAdded() || getActivity() == null || tvEstado == null) return;

                switch (estado) {
                    case 0:
                        tvEstado.setText("Estado: en cocina");
                        break;
                    case 1:
                        tvEstado.setText("Estado: listo para recoger");
                        lanzarNotificacionListo();
                        break;
                    case 2:
                        tvEstado.setText("Estado: entregado");
                        // Volvemos a la pantalla de productos
                        if (getActivity() != null) {
                            // Retrasamos 2 segundos la vuelta para que dé tiempo a leer el mensaje
                            mainHandler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (isAdded()) {
                                        NavController nav = NavHostFragment.findNavController(PedidoFragment.this);
                                        nav.navigate(R.id.nav_productos);
                                        Toast.makeText(getContext(), "¡Pedido entregado! Volviendo a la tienda...", Toast.LENGTH_LONG).show();
                                    }
                                }
                            }, 2000);
                        }
                        break;
                }
            }
        });
    }

    private void lanzarNotificacionListo() {
        if (notificacionMostrada) return;
        notificacionMostrada = true;
        Context ctx = getContext();
        if (ctx == null) return;
        NotificationManager manager = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel canal = new NotificationChannel(CANAL_ID, "Pedido listo", NotificationManager.IMPORTANCE_HIGH);
            manager.createNotificationChannel(canal);
        }
        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CANAL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("¡Pedido listo!")
                .setContentText("Tu pedido está listo para recoger.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);
        manager.notify(NOTIF_ID, builder.build());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        if (getContext() != null) ConfiguracionAPI.getCola(getContext()).cancelAll(TAG);
        if (socket != null) {
            socket.off("estado_pedido");
            socket.disconnect();
            socket.close();
            socket = null;
        }
        vistaRef = null;
    }
}