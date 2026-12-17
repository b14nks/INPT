package local.inpt.checks;

import android.app.Activity;
import android.os.Bundle;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

public class Fields extends Activity {
  EditText field;

  public void onCreate(Bundle state) {
    super.onCreate(state);
    field = new EditText(this);
    field.setGravity(android.view.Gravity.TOP);
    setContentView(field);
  }

  void reset(int type) {
    field.setText("");
    field.setInputType(type);
    field.requestFocus();
    InputMethodManager m = getSystemService(InputMethodManager.class);
    m.restartInput(field);
    m.showSoftInput(field, 0);
  }
}
