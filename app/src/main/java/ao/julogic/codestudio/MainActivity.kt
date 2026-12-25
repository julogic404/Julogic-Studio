package ao.julogic.codestudio

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import ao.julogic.codestudio.databinding.ActivityMainBinding
import ao.julogic.codestudio.security.IntegrityGate
import ao.julogic.codestudio.update.ForceUpdateGate
import ao.julogic.codestudio.util.PermissionsBootstrap

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        configurarTerminal() // antes de o sistema repor ecrãs com terminal
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HomeFragment())
                .commit()
        }

        // Verificação de integridade (assinatura + anti-tamper + debugger).
        IntegrityGate.enforce(this)

        // Bloqueio de actualização obrigatória (force:true).
        ForceUpdateGate.enforce(this)

        // Pede permissões necessárias apenas na primeira abertura.
        PermissionsBootstrap.request(this)
    }
}