/*
 This is the source code of exteraGram for Android.
 Copyright @exteraGram, 2022-2026
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.
*/
package com.exteragram.messenger.plugins.hooks;

import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.utils.AppUtils;
import de.robv.android.xposed.XC_MethodHook;
import org.mvel2.MVEL;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Filter evaluated before or after a hooked method, matching the ExteraGram SDK contract. */
public final class HookFilter {
    private static final int UNKNOWN=0, OR=1, CONDITION=2,
        ARG_EQ=3, ARG_NE=4, ARG_INSTANCE=5, ARG_FALSE=6, ARG_NULL=7, ARG_TRUE=8, ARG_NOT_NULL=9,
        RESULT_EQ=10, RESULT_NE=11, RESULT_FALSE=12, RESULT_INSTANCE=13, RESULT_NULL=14,
        RESULT_TRUE=15, RESULT_NOT_NULL=16;

    private final String filterType;
    private final int typeId;
    private volatile CompiledCondition compiledCondition;
    private Integer argIndex;
    private ArrayList<HookFilter> orFilters;
    private String mvelExpression;
    private Class<?> instanceOf;
    private Object object;

    public HookFilter(String filterType) {
        this.filterType = filterType == null ? "" : filterType;
        this.typeId = typeIdFor(this.filterType);
    }

    public String getFilterType() { return filterType; }
    public Integer getArgIndex() { return argIndex; }
    public void setArgIndex(Integer value) { argIndex = value; }
    public ArrayList<HookFilter> getOrFilters() { return orFilters; }
    public void setOrFilters(ArrayList<HookFilter> value) { orFilters = value; }
    public String getMvelExpression() { return mvelExpression; }
    public void setMvelExpression(String value) { mvelExpression = value; }
    public Class<?> getInstanceOf() { return instanceOf; }
    public void setInstanceOf(Class<?> value) { instanceOf = value; }
    public Object getObject() { return object; }
    public void setObject(Object value) { object = value; }

    public boolean execute(XC_MethodHook.MethodHookParam param, boolean isBefore) {
        if (param == null) return false;
        try {
            switch (typeId) {
                case OR:
                    ArrayList<HookFilter> filters = orFilters;
                    if (filters != null) {
                        for (HookFilter filter : filters) {
                            if (filter != null && filter.execute(param, isBefore)) return true;
                        }
                    }
                    return false;
                case CONDITION: {
                    String expression = mvelExpression;
                    if (expression == null || expression.isEmpty()) return false;
                    Serializable compiled = getCompiledExpression(expression);
                    if (compiled == null) return false;
                    Map<String,Object> vars = new HashMap<>(4);
                    vars.put("param", param);
                    vars.put("result", isBefore ? null : param.getResult());
                    vars.put("object", object);
                    Object result = MVEL.executeExpression(compiled, param.thisObject, vars, Boolean.class);
                    return Boolean.TRUE.equals(result);
                }
                case ARG_EQ: case ARG_NE: case ARG_INSTANCE: case ARG_FALSE:
                case ARG_NULL: case ARG_TRUE: case ARG_NOT_NULL: {
                    Integer index = argIndex;
                    Object[] args = param.args;
                    if (index == null || index < 0 || index >= args.length) return false;
                    Object value = args[index];
                    switch (typeId) {
                        case ARG_EQ: return valuesEqual(value, object);
                        case ARG_NE: return !valuesEqual(value, object);
                        case ARG_INSTANCE: return instanceOf != null && instanceOf.isInstance(value);
                        case ARG_FALSE: return value instanceof Boolean && !((Boolean)value);
                        case ARG_NULL: return value == null;
                        case ARG_TRUE: return Boolean.TRUE.equals(value);
                        case ARG_NOT_NULL: return value != null;
                        default: return false;
                    }
                }
                case RESULT_EQ: case RESULT_NE: case RESULT_FALSE: case RESULT_INSTANCE:
                case RESULT_NULL: case RESULT_TRUE: case RESULT_NOT_NULL: {
                    if (isBefore) return false;
                    Object result = param.getResult();
                    switch (typeId) {
                        case RESULT_EQ: return valuesEqual(result, object);
                        case RESULT_NE: return !valuesEqual(result, object);
                        case RESULT_FALSE: return result instanceof Boolean && !((Boolean)result);
                        case RESULT_INSTANCE: return instanceOf != null && instanceOf.isInstance(result);
                        case RESULT_NULL: return result == null;
                        case RESULT_TRUE: return Boolean.TRUE.equals(result);
                        case RESULT_NOT_NULL: return result != null;
                        default: return false;
                    }
                }
                default: return false;
            }
        } catch (Throwable error) {
            AppUtils.log("Hook filter evaluation failed (" + filterType + ")", error);
            return false;
        }
    }

    private Serializable getCompiledExpression(String source) {
        CompiledCondition current = compiledCondition;
        if (current != null && current.source.equals(source)) return current.expression;
        Serializable compiled;
        try {
            compiled = MVEL.compileExpression(source);
        } catch (Throwable error) {
            AppUtils.log("Unable to compile hook filter expression", error);
            compiled = null;
        }
        compiledCondition = new CompiledCondition(source, compiled);
        return compiled;
    }

    private static boolean valuesEqual(Object a, Object b) {
        if (a == b || (a != null && a.equals(b))) return true;
        if (a instanceof Number && b instanceof Number) {
            Number x=(Number)a, y=(Number)b;
            if (a instanceof Double || a instanceof Float || b instanceof Double || b instanceof Float)
                return Double.compare(x.doubleValue(), y.doubleValue()) == 0;
            return x.longValue() == y.longValue();
        }
        return false;
    }

    private static int typeIdFor(String type) {
        if (PluginsConstants.HookFilterTypes.OR.equals(type)) return OR;
        if (PluginsConstants.HookFilterTypes.CONDITION.equals(type)) return CONDITION;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_EQUAL.equals(type)) return ARG_EQ;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_NOT_EQUAL.equals(type)) return ARG_NE;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_IS_INSTANCE_OF.equals(type)) return ARG_INSTANCE;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_IS_FALSE.equals(type)) return ARG_FALSE;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_IS_NULL.equals(type)) return ARG_NULL;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_IS_TRUE.equals(type)) return ARG_TRUE;
        if (PluginsConstants.HookFilterTypes.ARGUMENT_NOT_NULL.equals(type)) return ARG_NOT_NULL;
        if (PluginsConstants.HookFilterTypes.RESULT_EQUAL.equals(type)) return RESULT_EQ;
        if (PluginsConstants.HookFilterTypes.RESULT_NOT_EQUAL.equals(type)) return RESULT_NE;
        if (PluginsConstants.HookFilterTypes.RESULT_IS_FALSE.equals(type)) return RESULT_FALSE;
        if (PluginsConstants.HookFilterTypes.RESULT_IS_INSTANCE_OF.equals(type)) return RESULT_INSTANCE;
        if (PluginsConstants.HookFilterTypes.RESULT_IS_NULL.equals(type)) return RESULT_NULL;
        if (PluginsConstants.HookFilterTypes.RESULT_IS_TRUE.equals(type)) return RESULT_TRUE;
        if (PluginsConstants.HookFilterTypes.RESULT_NOT_NULL.equals(type)) return RESULT_NOT_NULL;
        return UNKNOWN;
    }

    private static final class CompiledCondition {
        final String source;
        final Serializable expression;
        CompiledCondition(String source, Serializable expression) {
            this.source = source;
            this.expression = expression;
        }
    }
}
