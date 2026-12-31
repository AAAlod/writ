// Forge 47.4.10 omits LivingConversionEvent.Post for these three one-to-one conversions.
// Observe the returned mob or the entity about to be added, without replacing any vanilla calls.
function initializeCoreMod() {
    var API = Java.type('net.minecraftforge.coremod.api.ASMAPI');
    var Op = Java.type('org.objectweb.asm.Opcodes');
    var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
    var InsnNode = Java.type('org.objectweb.asm.tree.InsnNode');
    var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
    var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');

    function conversion(type, method, srg, desc, call, callSrg, callDesc, after) {
        return {
            target: {type: 'CLASS', name: 'net.minecraft.world.entity.' + type},
            transformer: function(node) {
                for (var i = 0; i < node.methods.size(); ++i) {
                    var m = node.methods.get(i);
                    if ((String(m.name) !== method && String(m.name) !== srg) || String(m.desc) !== desc) continue;
                    for (var n = m.instructions.getFirst(); n !== null; n = n.getNext()) {
                        if (n.getOpcode() !== Op.INVOKEVIRTUAL || String(n.desc) !== callDesc ||
                                (String(n.name) !== call && String(n.name) !== callSrg)) continue;
                        var hook = new InsnList();
                        hook.add(new InsnNode(Op.DUP));
                        hook.add(new VarInsnNode(Op.ALOAD, 0));
                        hook.add(new MethodInsnNode(Op.INVOKESTATIC, 'ke/writ/Conversions', 'inherit',
                            '(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V', false));
                        if (after) m.instructions.insert(n, hook);
                        else m.instructions.insertBefore(n, hook);
                        m.maxStack += 2;
                        return node;
                    }
                }
                API.log('WARN', 'Writ could not identify conversion in ' + type + '.' + method);
                return node;
            }
        };
    }

    return {
        writ_freeze: conversion('monster.Skeleton', 'doFreezeConversion', 'm_149840_', '()V',
            'convertTo', 'm_21406_', '(Lnet/minecraft/world/entity/EntityType;Z)Lnet/minecraft/world/entity/Mob;', true),
        writ_shear: conversion('animal.MushroomCow', 'shearInternal', 'shearInternal',
            '(Lnet/minecraft/sounds/SoundSource;)Ljava/util/List;',
            'addFreshEntity', 'm_7967_', '(Lnet/minecraft/world/entity/Entity;)Z', false),
        writ_metamorphosis: conversion('animal.frog.Tadpole', 'ageUp', 'm_218722_', '()V',
            'addFreshEntityWithPassengers', 'm_47205_', '(Lnet/minecraft/world/entity/Entity;)V', false)
    };
}
