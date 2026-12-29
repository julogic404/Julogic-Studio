/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
        ao.julogic.codestudio.model.IdiomaModelo.ingles = ao.julogic.codestudio.util.tr("pt", "en") == "en"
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