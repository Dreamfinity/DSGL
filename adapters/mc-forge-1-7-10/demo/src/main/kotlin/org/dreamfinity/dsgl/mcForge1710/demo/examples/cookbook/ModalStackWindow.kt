package org.dreamfinity.dsgl.mcForge1710.demo.examples.cookbook

import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.modalBody
import org.dreamfinity.dsgl.core.components.modal.modalFooter
import org.dreamfinity.dsgl.core.components.modal.modalHeader
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.components.modal.modalTitle
import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.mcForge1710.demo.examples.containers.centeredFlexWrapper

class ModalStackWindow : DsglWindow() {
    override fun render() =
        ui {
            centeredFlexWrapper {
                modalStackRecipe()
            }
        }
}

@UiComponent
private fun UiScope.modalStackRecipe() {
    var modals by useState(emptyList<ModalSpec>())

    fun removeModal(key: String) {
        modals = modals.filterNot { it.key == key }
    }

    modalPortal(modals = modals, key = "recipe.modal.host") {
        button("Open modal", {
            onMouseClick = {
                // A modal key must be unique among the open modals, so a second press before the first one lands is
                // ignored rather than pushing a duplicate.
                if (modals.none { it.key == "recipe.modal.basic" }) {
                    modals +=
                        ModalSpec(
                            key = "recipe.modal.basic",
                            onHide = { removeModal("recipe.modal.basic") },
                        ) { scope ->
                            modalHeader(closeButton = true, onHide = scope.dismiss) {
                                modalTitle("Recipe modal")
                            }
                            modalBody {
                                text("Modal content")
                                button("Open another modal", {
                                    onMouseClick = {
                                    }
                                })
                            }
                            modalFooter {
                                button("Close", { onMouseClick = { scope.dismiss?.invoke() } })
                            }
                        }
                }
            }
        })
    }
}
